package com.waseem.juzamma

import androidx.compose.ui.graphics.Color
import android.content.Context
import kotlinx.coroutines.Dispatchers
import org.json.JSONArray
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class Surah(val number: Int, val name: String, val ayahCount: Int)

// folder: ملفات آية آية من everyayah.com
// surahServer: لقارئ ما عنده إلا السورة كاملة (من mp3quran.net)
data class Reciter(val name: String, val folder: String, val surahServer: String? = null)

// جزء من نص الآية، مع قاعدة التجويد (حرف) إن وجدت
data class Seg(val text: String, val rule: Char?)

// الآية بنص مصحف المدينة (مجمع الملك فهد)
// words: كلمات الآية كما تُكتب في المصحف، keys: نفس الكلمات بالإملاء العادي للمقارنة في التسميع
data class Ayah(val number: Int, val text: String, val words: List<String>, val keys: List<String>)

val reciters = listOf(
    Reciter("إسلام صبحي", "", "https://cdn.mp3quran.net/audio/islam-sobhi/r1/"),
    Reciter("عبد الله بصفر", "Abdullah_Basfar_192kbps"),
    Reciter("علي الحذيفي", "Hudhaify_128kbps"),
    // الحصري المعلّم: تلاوة تعليمية بتجويد واضح ومتأنٍّ
    Reciter("الحصري المعلّم", "Husary_Muallim_128kbps")
)

// سور جزء عم من النبأ إلى الناس
val juzAmma = listOf(
    Surah(78, "النبأ", 40), Surah(79, "النازعات", 46), Surah(80, "عبس", 42),
    Surah(81, "التكوير", 29), Surah(82, "الانفطار", 19), Surah(83, "المطففين", 36),
    Surah(84, "الانشقاق", 25), Surah(85, "البروج", 22), Surah(86, "الطارق", 17),
    Surah(87, "الأعلى", 19), Surah(88, "الغاشية", 26), Surah(89, "الفجر", 30),
    Surah(90, "البلد", 20), Surah(91, "الشمس", 15), Surah(92, "الليل", 21),
    Surah(93, "الضحى", 11), Surah(94, "الشرح", 8), Surah(95, "التين", 8),
    Surah(96, "العلق", 19), Surah(97, "القدر", 5), Surah(98, "البينة", 8),
    Surah(99, "الزلزلة", 8), Surah(100, "العاديات", 11), Surah(101, "القارعة", 11),
    Surah(102, "التكاثر", 8), Surah(103, "العصر", 3), Surah(104, "الهمزة", 9),
    Surah(105, "الفيل", 5), Surah(106, "قريش", 4), Surah(107, "الماعون", 7),
    Surah(108, "الكوثر", 3), Surah(109, "الكافرون", 6), Surah(110, "النصر", 3),
    Surah(111, "المسد", 5), Surah(112, "الإخلاص", 4), Surah(113, "الفلق", 5),
    Surah(114, "الناس", 6)
)

const val BASMALA = "بِسۡمِ ٱللَّهِ ٱلرَّحۡمَٰنِ ٱلرَّحِيمِ"

fun ayahUrl(reciter: Reciter, surah: Int, ayah: Int): String =
    "https://everyayah.com/data/${reciter.folder}/" +
        String.format(Locale.US, "%03d%03d.mp3", surah, ayah)

fun surahUrl(server: String, surah: Int): String =
    server + String.format(Locale.US, "%03d.mp3", surah)

// ===== قراءة عدة سور =====
// ترتيب السور: من الناس إلى الكافرون يمشي تنازلي، ومن النبأ إلى الناس تصاعدي
fun multiOrder(from: Surah, to: Surah): List<Surah> =
    if (from.number >= to.number) juzAmma.filter { it.number in to.number..from.number }.sortedByDescending { it.number }
    else juzAmma.filter { it.number in from.number..to.number }

// مقطع الآيات لكل سورة: أول سورة تبدأ من آيتها، وآخر سورة تنتهي عند آيتها، والباقي كامل
fun multiRangeFor(s: Surah, from: Surah, fromAyah: String, to: Surah, toAyah: String): Pair<Int, Int> {
    val f = if (s == from) (fromAyah.toIntOrNull() ?: 1).coerceIn(1, s.ayahCount) else 1
    val t = if (s == to) (toAyah.toIntOrNull() ?: s.ayahCount).coerceIn(f, s.ayahCount) else s.ayahCount
    return f to t
}

// ===== ألوان التجويد =====
data class TajweedRule(val name: String, val color: Color)

val tajweedRules = mapOf(
    // ألوان وسيم، مع تعديل بسيط عشان ما يتشابه لونين
    'm' to TajweedRule("مد لازم", Color(0xFF8B0000)),          // أحمر داكن جدًا
    'o' to TajweedRule("مد واجب", Color(0xFFE74C3C)),          // أحمر ناصع
    'p' to TajweedRule("مد جائز", Color(0xFFE67E22)),          // برتقالي محمر
    'n' to TajweedRule("مد طبيعي", Color(0xFFD4AC0D)),         // أصفر ذهبي
    'q' to TajweedRule("قلقلة", Color(0xFF3498DB)),            // أزرق سماوي
    'i' to TajweedRule("إقلاب", Color(0xFF1F3A93)),            // كحلي
    'a' to TajweedRule("إدغام بغنة", Color(0xFFE91E8C)),       // وردي فاقع
    'u' to TajweedRule("إدغام بغير غنة", Color(0xFF7F8C8D)),   // رمادي غامق
    'f' to TajweedRule("إخفاء", Color(0xFF9B59B6)),            // بنفسجي
    'g' to TajweedRule("غنة", Color(0xFF16A085)),              // تركواز غامق
    // أحكام ما كانت في قائمتك
    'w' to TajweedRule("إدغام شفوي", Color(0xFF795548)),       // بني
    'c' to TajweedRule("إخفاء شفوي", Color(0xFF808000)),       // زيتوني
    'd' to TajweedRule("إدغام متجانسين", Color(0xFF34495E)),   // رمادي أزرق غامق
    'b' to TajweedRule("إدغام متقاربين", Color(0xFFA1887F)),   // بيج
    'h' to TajweedRule("حرف لا يُنطق", Color(0xFFBDC3C7)),     // رمادي فاتح
    's' to TajweedRule("حرف لا يُنطق", Color(0xFFBDC3C7)),
    'l' to TajweedRule("حرف لا يُنطق", Color(0xFFBDC3C7))
)

// كل الأحكام تظهر في الشرح تحت زر التجويد
val tajweedLegend = listOf('m', 'o', 'p', 'n', 'q', 'i', 'a', 'u', 'f', 'g', 'w', 'c', 'd', 'b', 'h')

private val tajweedTag = Regex("\\[([a-z])(?::\\d+)?\\[([^\\]]*)\\]")

fun parseTajweed(text: String): List<Seg> {
    val out = mutableListOf<Seg>()
    var last = 0
    for (m in tajweedTag.findAll(text)) {
        if (m.range.first > last) out += Seg(text.substring(last, m.range.first), null)
        out += Seg(m.groupValues[2], m.groupValues[1][0])
        last = m.range.last + 1
    }
    if (last < text.length) out += Seg(text.substring(last), null)
    return keepMarksWithLetters(out)
}

private fun isMark(c: Char) = Character.getType(c) == Character.NON_SPACING_MARK.toInt()

// الحركة لازم تبقى مع حرفها في نفس اللون، وإلا الجوال يرسمها بعيد عن الحرف.
// إذا جزء ملوّن يبدأ بحركة، نسحب الحرف اللي قبلها معها.
fun keepMarksWithLetters(segs: List<Seg>): List<Seg> {
    val out = segs.toMutableList()
    var i = 1
    while (i < out.size) {
        val cur = out[i]
        if (cur.text.isNotEmpty() && isMark(cur.text[0])) {
            val prev = out[i - 1]
            var k = prev.text.length
            while (k > 0 && isMark(prev.text[k - 1])) k--
            if (k > 0) k-- // الحرف نفسه
            val moved = prev.text.substring(k)
            out[i] = Seg(moved + cur.text, cur.rule ?: prev.rule)
            if (k == 0) { out.removeAt(i - 1); i-- } else out[i - 1] = Seg(prev.text.substring(0, k), prev.rule)
        }
        i++
    }
    return out
}

// عدد الحروف اللي نشيلها من بداية الآية الأولى عشان نحذف البسملة
private fun basmalaCut(plain: String): Int {
    val words = plain.trim().split(Regex("\\s+"))
    if (words.size <= 4 || normalizeArabic(words[0]).filter { it in 'ء'..'ي' } != "بسم") return 0
    var spaces = 0
    for ((i, c) in plain.withIndex()) {
        if (c == ' ') {
            spaces++
            if (spaces == 4) return i + 1
        }
    }
    return 0
}

private fun dropChars(segs: List<Seg>, n: Int): List<Seg> {
    var left = n
    val out = mutableListOf<Seg>()
    for (s in segs) {
        when {
            left <= 0 -> out += s
            s.text.length <= left -> left -= s.text.length
            else -> { out += Seg(s.text.substring(left), s.rule); left = 0 }
        }
    }
    return out
}

// ===== نص المصحف من داخل التطبيق (بدون إنترنت) =====
private var juzCache: JSONArray? = null

private val letter = Regex("[\\u0621-\\u064A\\u0671]")

fun loadLocalSurah(context: Context, surah: Int): List<Ayah> {
    val all = juzCache ?: JSONArray(
        context.assets.open("juz30.json").bufferedReader().use { it.readText() }
    ).also { juzCache = it }
    val out = mutableListOf<Ayah>()
    for (i in 0 until all.length()) {
        val o = all.getJSONObject(i)
        if (o.getInt("s") != surah) continue
        // نشيل رقم الآية من آخر النص، ونضيفه بنفسنا وقت العرض
        val text = o.getString("t").replace(Regex("[\\u00A0\\s]*[\\u0660-\\u0669]+\\s*$"), "").trim()
        val words = text.split(Regex("\\s+")).filter { letter.containsMatchIn(it) }
        val plain = o.getString("e").split(Regex("\\s+")).filter { it.isNotEmpty() }
        val keys = if (plain.size == words.size) plain.map { quranKey(it) } else words.map { quranKey(it) }
        out += Ayah(o.getInt("a"), text, words, keys)
    }
    return out
}

// ألوان التجويد من الإنترنت (تشتغل بس لما تفعّل زر التجويد)
suspend fun loadTajweed(surah: Int): List<List<Seg>> = withContext(Dispatchers.IO) {
    val conn = URL("https://api.alquran.cloud/v1/surah/$surah/quran-tajweed")
        .openConnection() as HttpURLConnection
    conn.connectTimeout = 15000
    conn.readTimeout = 20000
    try {
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val arr = JSONObject(body).getJSONObject("data").getJSONArray("ayahs")
        List(arr.length()) { i ->
            var segs = parseTajweed(arr.getJSONObject(i).getString("text"))
            if (i == 0) {
                val cut = basmalaCut(segs.joinToString("") { it.text })
                if (cut > 0) segs = dropChars(segs, cut)
            }
            segs
        }
    } finally {
        conn.disconnect()
    }
}

// صوت الكلمة الصحيحة في التسميع (كلمة كلمة من quran.com)
fun wordAudioUrls(surah: Int, ayah: Int, word: Int): List<String> {
    val f = String.format(Locale.US, "%03d_%03d_%03d.mp3", surah, ayah, word)
    return listOf("https://audio.qurancdn.com/wbw/$f", "https://verses.quran.com/wbw/$f")
}

// ===== توحيد الكتابة =====
fun normalizeArabic(s: String): String {
    val sb = StringBuilder()
    for (c in s) {
        when (c) {
            'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
            'ة' -> sb.append('ه')
            'ى' -> sb.append('ي')
            in '٠'..'٩' -> sb.append('0' + (c - '٠'))
            in 'ً'..'ٟ', 'ٰ', 'ـ' -> {} // حذف التشكيل والتطويل
            else -> sb.append(c)
        }
    }
    return sb.toString()
}

// كلمة القرآن بشكل بسيط للمقارنة في التسميع
fun quranKey(word: String): String =
    normalizeArabic(word)
        .replace('ؤ', 'و').replace('ئ', 'ي').replace("ء", "")
        .filter { it in 'ا'..'ي' || it == 'ب' }

fun distance(a: String, b: String): Int {
    val dp = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        var prev = dp[0]
        dp[0] = i
        for (j in 1..b.length) {
            val tmp = dp[j]
            dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = tmp
        }
    }
    return dp[b.length]
}

// فروق كتابة بس (مو نطق): نساويها
private val soundAlike = mapOf('ة' to 'ه', 'ى' to 'ي')

// حروف مخارجها قريبة: لو قلت وحدة مكان الثانية فهذا غلط في النطق (مثل أعوز بدل أعوذ)
private val letterNames = mapOf(
    'ذ' to "الذال", 'ز' to "الزاي", 'ظ' to "الظاء", 'ض' to "الضاد", 'د' to "الدال",
    'ث' to "الثاء", 'س' to "السين", 'ص' to "الصاد", 'ت' to "التاء", 'ط' to "الطاء",
    'ق' to "القاف", 'ك' to "الكاف", 'ح' to "الحاء", 'ه' to "الهاء"
)
private val closeLetters = listOf("ذز", "ذد", "ظز", "ظض", "ضد", "ذظ", "ثس", "ثت", "صس", "طت", "قك", "حه")
    .flatMap { listOf(it[0] to it[1], it[1] to it[0]) }.toSet()

// إذا الكلمة نفسها بس حرف (أو أكثر) انقال بحرف قريب منه: نرجع وصف الغلط، مثل "الذال نطقتها الزاي"
fun pronunciationSlip(said: String, correct: String): String? {
    if (said.length != correct.length || said == correct) return null
    val diffs = said.indices.filter { said[it] != correct[it] }
    if (diffs.isEmpty() || diffs.size > 2) return null
    if (!diffs.all { (correct[it] to said[it]) in closeLetters }) return null
    return diffs.joinToString("، ") { "${letterNames[correct[it]]} نطقتها ${letterNames[said[it]]}" }
}
fun soundKey(k: String) = String(CharArray(k.length) { soundAlike[k[it]] ?: k[it] })

// هيكل الكلمة: بدون حروف المد في وسطها (الرحمان = الرحمن)
fun skeleton(k: String) = if (k.length <= 2) k else k[0] + k.substring(1).filter { it != 'ا' && it != 'و' && it != 'ي' }

// تشابه أوسع: نستخدمه بس لما يكون فيه دليل من اللي بعدها إنك قرأت صح
fun looseSimilar(a: String, b: String): Boolean {
    if (similar(a, b)) return true
    if (a.isEmpty() || b.isEmpty()) return false
    val x = soundKey(a); val y = soundKey(b)
    val len = maxOf(x.length, y.length)
    if (len < 4) return false
    if (distance(skeleton(x), skeleton(y)) <= 1) return true
    // لازم يبدأ أو ينتهي بنفس الحرف، والفرق ما يزيد عن الثلث
    return (x.first() == y.first() || x.last() == y.last()) && distance(x, y) <= len / 3
}

// كلمات يقولها الجهاز من الأصوات الجانبية (تنهيدة، تردد): نتجاهلها
private val fillers = setOf("اه", "ام", "امم", "ااه", "هم", "اا", "ء")

fun similar(a: String, b: String): Boolean {
    if (a == b) return true
    if (a.isEmpty() || b.isEmpty()) return false
    val x = soundKey(a)
    val y = soundKey(b)
    if (x == y || (x.length >= 4 && skeleton(x) == skeleton(y))) return true
    val d = distance(x, y)
    val len = maxOf(x.length, y.length)
    // فرق حرف لكل ٣ حروف تقريبًا (بعد ما نساوي الحروف المتشابهة بالصوت)
    return if (len <= 3) d <= 1 else d <= maxOf(1, Math.round(len * 0.3f))
}

// مطابقة شبه تامة (فرق حرف واحد بس)
fun closeMatch(a: String, b: String): Boolean = a == b || (a.isNotEmpty() && b.isNotEmpty() && distance(a, b) <= 1)

// كلمة متوقعة في التسميع
// rasm = الكلمة بالرسم العثماني بدون تشكيل (نموذج القرآن أحيانًا يكتبها كذا)
data class TWord(val ayah: Int, val word: Int, val display: String, val key: String, val rasm: String = quranKey(display))

// غلط في التسميع: رقم الكلمة، الآية، الكلمة الصحيحة، واللي قاله المستخدم
data class Mistake(val index: Int, val ayah: Int, val correct: String, val said: String)

// cutStart = أول كلمة في الجلسة هي الكلمة اللي بعد المتوقعة: غالبًا الجهاز ما لحق يسمع أول كلمة
data class TasmeeResult(val matched: Int, val errorAt: Int?, val wrongWord: String?, val cutStart: Boolean = false)

// نقارن اللي قاله المستخدم بالكلمات المتوقعة، من كلمة البداية
fun alignRecitation(expected: List<TWord>, start: Int, spokenRaw: String, final: Boolean): TasmeeResult {
    // الكلمات كما انكتبت + مفاتيحها، بنفس الترتيب (عشان نعرض الكلمة الغلط صح)
    val raw = spokenRaw.trim().split(Regex("\\s+")).filter { quranKey(it).isNotEmpty() }
    val spoken = raw.map { quranKey(it) }
    val limit = if (final) spoken.size else spoken.size - 1 // آخر كلمة في النتيجة المؤقتة ممكن تتغير
    var p = start
    var i = 0
    fun exp(k: Int) = expected.getOrNull(k)?.key
    while (i < limit && p < expected.size) {
        val w = spoken[i]
        val e0 = exp(p)!!
        val e1 = exp(p + 1)
        val r0 = expected[p].rasm
        val slip = pronunciationSlip(soundKey(w), soundKey(e0))
        when {
            // نفس الكلمة بالرسم العثماني (الصلوة = الصلاة)
            r0.isNotEmpty() && r0 != e0 && w == r0 -> { p++; i++ }
            // الكلمة صح بس حرف منها انقال بمخرج ثاني (أعوز بدل أعوذ): غلط نطق
            slip != null && !final && i > spoken.size - 3 -> return TasmeeResult(p, null, null)
            slip != null -> return TasmeeResult(p, p, "${raw.getOrNull(i) ?: w} ($slip)")
            similar(w, e0) -> { p++; i++ }
            // الجهاز أحيانًا يقسم كلمة لكلمتين أو يدمج كلمتين في وحدة: نقبلها بس إذا كانت مطابقة تقريبًا
            i + 1 < spoken.size && closeMatch(w + spoken[i + 1], e0) -> { p++; i += 2 }
            e1 != null && closeMatch(w, e0 + e1) -> { p += 2; i++ }
            // أول الجلسة: الجهاز ممكن يقص أول حرف أو حرفين من الكلمة وهو يرجع يسمع
            i == 0 && w.length < e0.length && e0.length - w.length <= 2 && e0.endsWith(w) -> { p++; i++ }
            // أول الجلسة: آخر كلمة من اللي قبل انسمعت مرة ثانية، ما هي غلط
            i == 0 && p > 0 && similar(w, exp(p - 1)!!) -> i++
            // صوت جانبي ("اه"، "امم"): نتجاهله
            w in fillers -> i++
            // الجهاز سمع الكلمة غلط شوي، لكن اللي بعدها مطابقة: يعني قرأتها صح
            e1 != null && i + 1 < spoken.size && looseSimilar(w, e0) && similar(spoken[i + 1], e1) -> { p++; i++ }
            // آخر كلمة في الجلسة وما بعدها شي نتأكد منه: نقبلها إذا قريبة
            final && i == spoken.size - 1 && looseSimilar(w, e0) -> { p++; i++ }
            // صححت نفسك على طول: الكلمة اللي بعدها هي الصحيحة
            i + 1 < limit && similar(spoken[i + 1], e0) && !similar(spoken[i + 1], e1 ?: "") -> i++
            // النتيجة المؤقتة تتغير كثير: ما نحكم بغلط إلا إذا الجهاز كمّل بعدها كلمتين
            !final && i > spoken.size - 3 -> return TasmeeResult(p, null, null)
            // ما نتخطى أي كلمة: إذا ما تطابقت فهي غلط
            else -> return TasmeeResult(p, p, raw.getOrNull(i) ?: w, cutStart = i == 0 && e1 != null && similar(w, e1))
        }
    }
    return TasmeeResult(p, null, null)
}

// ===== الأرقام المنطوقة =====
private val units = mapOf(
    "واحد" to 1, "وحده" to 1, "اول" to 1, "الاولي" to 1,
    "اثنين" to 2, "اثنان" to 2, "اتنين" to 2, "ثنتين" to 2, "الثانيه" to 2,
    "ثلاثه" to 3, "ثلاث" to 3, "تلاته" to 3, "تلات" to 3, "الثالثه" to 3,
    "اربعه" to 4, "اربع" to 4, "الرابعه" to 4,
    "خمسه" to 5, "خمس" to 5, "الخامسه" to 5,
    "سته" to 6, "ست" to 6, "السادسه" to 6,
    "سبعه" to 7, "سبع" to 7, "السابعه" to 7,
    "ثمانيه" to 8, "ثمان" to 8, "ثمنيه" to 8, "تمنيه" to 8, "الثامنه" to 8,
    "تسعه" to 9, "تسع" to 9, "التاسعه" to 9,
    "عشره" to 10, "عشر" to 10, "العاشره" to 10
)
private val tens = mapOf(
    "عشرين" to 20, "ثلاثين" to 30, "تلاتين" to 30, "اربعين" to 40
)
private val teens = mapOf(
    "احدعش" to 11, "حداش" to 11, "اثنعش" to 12, "اطناش" to 12,
    "ثلطعش" to 13, "تلتاش" to 13, "اربعطعش" to 14, "اربعتاش" to 14,
    "خمسطعش" to 15, "خمستاش" to 15, "ستطعش" to 16, "ستاش" to 16,
    "سبعطعش" to 17, "سبعتاش" to 17, "ثمنطعش" to 18, "تمنتاش" to 18,
    "تسعطعش" to 19, "تسعتاش" to 19
)

// يحوّل الأرقام المنطوقة إلى أرقام: "من ايه ثلاثه الى خمسه وعشرين" ← "من ايه 3 الى 25"
fun wordsToDigits(text: String): String {
    val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
    val out = mutableListOf<String>()
    // الكلمة نفسها، أو بدون "و" أو "ل" في أولها
    fun forms(w: String) = listOf(w, w.removePrefix("و"), w.removePrefix("ل"), w.removePrefix("لل"))
    fun unitOf(w: String) = forms(w).firstNotNullOfOrNull { units[it] }
    fun tenOf(w: String) = forms(w).firstNotNullOfOrNull { tens[it] }
    fun teenOf(w: String) = forms(w).firstNotNullOfOrNull { teens[it] }
    var i = 0
    while (i < words.size) {
        val w = words[i]
        val next = words.getOrNull(i + 1)
        val u = unitOf(w)
        when {
            teenOf(w) != null -> { out += teenOf(w).toString(); i++ }
            tenOf(w) != null -> { out += tenOf(w).toString(); i++ }
            u != null && next != null && tenOf(next) != null -> {
                out += (u + tenOf(next)!!).toString(); i += 2       // خمسه وعشرين
            }
            u != null && u < 10 && (next == "عشر" || next == "عشره") -> {
                out += (u + 10).toString(); i += 2                 // خمسه عشر
            }
            u != null -> { out += u.toString(); i++ }
            else -> { out += w; i++ }
        }
    }
    return out.joinToString(" ")
}

fun arabicDigits(n: Int): String {
    val d = "٠١٢٣٤٥٦٧٨٩"
    return n.toString().map { d[it - '0'] }.joinToString("")
}

// أسماء السور بالتشكيل، عشان محرك النطق يقولها صح (مثل الهُمَزَة بضم الهاء)
val surahNameVowelled: Map<Int, String> = mapOf(
    78 to "النَّبَأ",
    79 to "النَّازِعَات",
    80 to "عَبَسَ",
    81 to "التَّكْوِير",
    82 to "الانْفِطَار",
    83 to "المُطَفِّفِين",
    84 to "الانْشِقَاق",
    85 to "البُرُوج",
    86 to "الطَّارِق",
    87 to "الأَعْلَى",
    88 to "الغَاشِيَة",
    89 to "الفَجْر",
    90 to "البَلَد",
    91 to "الشَّمْس",
    92 to "اللَّيْل",
    93 to "الضُّحَى",
    94 to "الشَّرْح",
    95 to "التِّين",
    96 to "العَلَق",
    97 to "القَدْر",
    98 to "البَيِّنَة",
    99 to "الزَّلْزَلَة",
    100 to "العَادِيَات",
    101 to "القَارِعَة",
    102 to "التَّكَاثُر",
    103 to "العَصْر",
    104 to "الهُمَزَة",
    105 to "الفِيل",
    106 to "قُرَيْش",
    107 to "المَاعُون",
    108 to "الكَوْثَر",
    109 to "الكَافِرُون",
    110 to "النَّصْر",
    111 to "المَسَد",
    112 to "الإِخْلَاص",
    113 to "الفَلَق",
    114 to "النَّاس"
)

fun announceText(s: Surah) = "سُورَةُ " + (surahNameVowelled[s.number] ?: s.name)
