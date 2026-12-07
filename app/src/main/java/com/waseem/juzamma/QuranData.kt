package com.waseem.juzamma

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class Surah(val number: Int, val name: String, val ayahCount: Int)

// folder: ملفات آية آية من everyayah.com
// surahServer: لقارئ ما عنده إلا السورة كاملة (من mp3quran.net)
data class Reciter(val name: String, val folder: String, val surahServer: String? = null)

val reciters = listOf(
    Reciter("إسلام صبحي", "", "https://cdn.mp3quran.net/audio/islam-sobhi/r1/"),
    Reciter("عبد الله بصفر", "Abdullah_Basfar_192kbps"),
    Reciter("علي الحذيفي", "Hudhaify_128kbps")
)

fun surahUrl(server: String, surah: Int): String =
    server + String.format(Locale.US, "%03d.mp3", surah)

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

fun ayahUrl(reciter: Reciter, surah: Int, ayah: Int): String =
    "https://everyayah.com/data/${reciter.folder}/" +
        String.format(Locale.US, "%03d%03d.mp3", surah, ayah)

// نص السورة بالرسم العثماني
suspend fun loadAyat(surah: Int): List<String> = withContext(Dispatchers.IO) {
    val conn = URL("https://api.alquran.cloud/v1/surah/$surah/quran-uthmani")
        .openConnection() as HttpURLConnection
    conn.connectTimeout = 15000
    conn.readTimeout = 15000
    try {
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val arr = JSONObject(body).getJSONObject("data").getJSONArray("ayahs")
        List(arr.length()) { arr.getJSONObject(it).getString("text") }
    } finally {
        conn.disconnect()
    }
}

// توحيد الكتابة عشان الأوامر الصوتية تتطابق
fun normalizeArabic(s: String): String {
    val sb = StringBuilder()
    for (c in s) {
        when (c) {
            'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
            'ة' -> sb.append('ه')
            'ى' -> sb.append('ي')
            in '٠'..'٩' -> sb.append('0' + (c - '٠'))
            in 'ً'..'ٟ', 'ٰ' -> {} // حذف التشكيل
            else -> sb.append(c)
        }
    }
    return sb.toString()
}

// يحوّل الأرقام المنطوقة إلى أرقام: "من ايه ثلاثه الى خمسه وعشرين" ← "من ايه 3 الى 25"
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

fun wordsToDigits(text: String): String {
    val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
    val out = mutableListOf<String>()
    var i = 0
    fun unitOf(w: String) = units[w] ?: units[w.removePrefix("و")]
    fun tenOf(w: String) = tens[w] ?: tens[w.removePrefix("و")]
    while (i < words.size) {
        val w = words[i]
        val next = words.getOrNull(i + 1)
        when {
            teens[w] != null -> { out += teens[w].toString(); i++ }
            tenOf(w) != null -> { out += tenOf(w).toString(); i++ }
            units[w] != null && next != null && tenOf(next) != null -> {
                out += (units[w]!! + tenOf(next)!!).toString(); i += 2   // خمسه وعشرين
            }
            units[w] != null && next != null && (next == "عشر" || next == "عشره") && units[w]!! < 10 -> {
                out += (units[w]!! + 10).toString(); i += 2              // خمسه عشر
            }
            units[w] != null -> { out += units[w].toString(); i++ }
            else -> { out += w; i++ }
        }
    }
    return out.joinToString(" ")
}

fun arabicDigits(n: Int): String {
    val d = "٠١٢٣٤٥٦٧٨٩"
    return n.toString().map { d[it - '0'] }.joinToString("")
}
