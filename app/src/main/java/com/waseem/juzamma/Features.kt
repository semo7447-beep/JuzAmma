package com.waseem.juzamma

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.Locale

// ===== الوضع الليلي =====
object AppTheme {
    var mode by mutableIntStateOf(0)        // ٠ حسب الجوال، ١ فاتح، ٢ ليلي
    var systemDark by mutableStateOf(false)
    val dark: Boolean get() = mode == 2 || (mode == 0 && systemDark)
}

// ===== الصوت بدون إنترنت =====
// ملفات الصوت اللي حمّلتها تنحفظ في الجوال، والتشغيل ياخذها بدل الإنترنت
object OfflineAudio {
    @Volatile var dir: File? = null

    fun init(context: Context) { dir = File(context.filesDir, "audio").apply { mkdirs() } }

    private fun key(r: Reciter) = r.folder.ifEmpty { "islam-sobhi" }

    fun ayahFile(r: Reciter, s: Int, a: Int): File? =
        dir?.let { File(it, key(r) + "/" + String.format(Locale.US, "%03d%03d.mp3", s, a)) }

    fun surahFile(r: Reciter, s: Int): File? =
        dir?.let { File(it, key(r) + "/" + String.format(Locale.US, "%03d.mp3", s)) }

    // كل الملفات اللي يحتاجها القارئ للجزء كامل: (الملف في الجوال، رابطه)
    fun allFiles(r: Reciter): List<Pair<File, String>> {
        val out = mutableListOf<Pair<File, String>>()
        val server = r.surahServer
        if (server != null) {
            juzAmma.forEach { s -> surahFile(r, s.number)?.let { out += it to (server + String.format(Locale.US, "%03d.mp3", s.number)) } }
        } else {
            ayahFile(r, 1, 1)?.let { out += it to remoteAyahUrl(r, 1, 1) } // البسملة
            juzAmma.forEach { s ->
                for (a in 1..s.ayahCount) ayahFile(r, s.number, a)?.let { out += it to remoteAyahUrl(r, s.number, a) }
            }
        }
        return out
    }

    fun downloadedCount(r: Reciter): Pair<Int, Int> {
        val all = allFiles(r)
        return all.count { it.first.exists() && it.first.length() > 0 } to all.size
    }

    fun deleteAll(r: Reciter) { dir?.let { File(it, key(r)).deleteRecursively() } }

    // ينزّل اللي ناقص؛ يرجع عدد الملفات اللي فشلت
    fun download(r: Reciter, cancelled: () -> Boolean, progress: (Int, Int) -> Unit): Int {
        val all = allFiles(r)
        var done = 0
        var failed = 0
        for ((f, url) in all) {
            if (cancelled()) break
            if (!(f.exists() && f.length() > 0)) {
                try {
                    f.parentFile?.mkdirs()
                    val tmp = File(f.path + ".part")
                    val c = URL(url).openConnection() as HttpURLConnection
                    c.connectTimeout = 15000; c.readTimeout = 30000
                    c.inputStream.use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
                    c.disconnect()
                    tmp.renameTo(f)
                } catch (e: Exception) { failed++ }
            }
            done++
            progress(done, all.size)
        }
        return failed
    }
}

// ===== خريطة الحفظ والمراجعة =====
// حالة كل سورة: ٠ ما حفظتها، ١ جزء منها، ٢ حافظها
object Hifz {
    private fun p(c: Context) = c.getSharedPreferences("hifz", Context.MODE_PRIVATE)
    fun status(c: Context, s: Int) = p(c).getInt("st_$s", 0)
    fun setStatus(c: Context, s: Int, v: Int) {
        p(c).edit().putInt("st_$s", v).apply()
        if (v > 0 && lastReview(c, s) == 0L) markReviewed(c, s)
    }
    fun lastReview(c: Context, s: Int) = p(c).getLong("rv_$s", 0L)
    fun reviewCount(c: Context, s: Int) = p(c).getInt("rc_$s", 0)

    // راجعت السورة: الموعد الجاي يبعد أكثر (١، ٣، ٧، ١٤، ٣٠ يوم)
    fun markReviewed(c: Context, s: Int) {
        p(c).edit().putLong("rv_$s", System.currentTimeMillis()).putInt("rc_$s", reviewCount(c, s) + 1).apply()
    }

    private val steps = listOf(1, 3, 7, 14, 30)
    fun intervalDays(c: Context, s: Int) = steps[(reviewCount(c, s) - 1).coerceIn(0, steps.size - 1)]
    fun dueAt(c: Context, s: Int) = lastReview(c, s) + intervalDays(c, s) * 86_400_000L

    // السور اللي جا وقت مراجعتها، الأقدم أول
    fun dueToday(c: Context): List<Surah> = juzAmma
        .filter { status(c, it.number) > 0 && dueAt(c, it.number) <= System.currentTimeMillis() }
        .sortedBy { dueAt(c, it.number) }

    fun memorized(c: Context) = juzAmma.filter { status(c, it.number) > 0 }
}

// ===== سجل أخطائي في التسميع =====
data class SavedMistake(val surah: Int, val ayah: Int, val correct: String, val said: String, val time: Long)

object MistakeLog {
    private fun file(c: Context) = File(c.filesDir, "mistakes.json")

    fun all(c: Context): List<SavedMistake> = try {
        val a = JSONArray(file(c).readText())
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            SavedMistake(o.getInt("s"), o.getInt("a"), o.getString("c"), o.optString("w"), o.getLong("t"))
        }
    } catch (e: Exception) { emptyList() }

    fun add(c: Context, m: SavedMistake) {
        val list = (all(c) + m).takeLast(1000)
        val a = JSONArray()
        list.forEach { x -> a.put(JSONObject().put("s", x.surah).put("a", x.ayah).put("c", x.correct).put("w", x.said).put("t", x.time)) }
        try { file(c).writeText(a.toString()) } catch (e: Exception) { }
    }

    fun clear(c: Context) { file(c).delete() }
}

// ===== البحث بالصوت: تقرأ جزء من آية ونلقاها =====
data class AyahHit(val surah: Surah, val ayah: Int, val score: Float)

fun findAyahByVoice(context: Context, spoken: String): AyahHit? {
    val said = spoken.split(Regex("\\s+")).map { quranKey(it) }.filter { it.isNotEmpty() }
    if (said.size < 2) return null
    var best: AyahHit? = null
    for (s in juzAmma) {
        val ayat = try { loadLocalSurah(context, s.number) } catch (e: Exception) { continue }
        for (a in ayat) {
            // نضم الآية مع اللي بعدها عشان لو قرأت من آخر آية ودخلت في اللي بعدها
            val next = ayat.firstOrNull { it.number == a.number + 1 }?.keys ?: emptyList()
            val keys = a.keys + next
            if (keys.isEmpty()) continue
            for (start in 0 until a.keys.size) {
                var hit = 0
                var j = start
                for (w in said) {
                    if (j >= keys.size) break
                    if (distance(w, keys[j]) <= maxOf(1, keys[j].length / 3)) { hit++; j++ }
                    else if (j + 1 < keys.size && distance(w, keys[j + 1]) <= maxOf(1, keys[j + 1].length / 3)) { hit++; j += 2 }
                }
                val score = hit.toFloat() / said.size
                if (best == null || score > best.score) best = AyahHit(s, a.number, score)
            }
        }
    }
    return best?.takeIf { it.score >= 0.6f }
}

// ===== تذكير يومي بالمراجعة =====
object Reminder {
    const val CHANNEL = "review"

    fun schedule(c: Context, hour: Int, minute: Int) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute); set(Calendar.SECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, cal.timeInMillis, AlarmManager.INTERVAL_DAY, pending(c))
    }

    fun cancel(c: Context) {
        (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending(c))
    }

    private fun pending(c: Context) = PendingIntent.getBroadcast(
        c, 11, Intent(c, ReminderReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    // نرجّع التذكير بعد ما يطفي الجوال ويشتغل
    fun restore(c: Context) {
        val p = c.getSharedPreferences("settings", Context.MODE_PRIVATE)
        if (p.getBoolean("remind", false)) schedule(c, p.getInt("remindH", 20), p.getInt("remindM", 0))
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) { Reminder.restore(c); return }
        val due = Hifz.dueToday(c)
        val text = when {
            due.isNotEmpty() -> "جا وقت مراجعة: " + due.take(3).joinToString("، ") { "سورة ${it.name}" } +
                (if (due.size > 3) " و${arabicDigits(due.size - 3)} غيرها" else "")
            Hifz.memorized(c).isEmpty() -> "ابدأ حفظك اليوم: سورة الناس"
            else -> "ما شاء الله، مراجعتك اليوم مكتملة. سمّع سورة وحدة عشان تثبت حفظك"
        }
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "تذكير المراجعة", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(
            c, 0, Intent(c, MainActivity::class.java).putExtra("openReview", true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(c, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("مراجعة حفظك 📖")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try { nm.notify(21, n) } catch (e: SecurityException) { }
    }

    companion object { const val CHANNEL_ID = Reminder.CHANNEL }
}
