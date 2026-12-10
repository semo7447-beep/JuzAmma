package com.waseem.juzamma

// كل اللي فهمناه من جملة واحدة. ممكن الجملة فيها أكثر من أمر:
// "سورة الناس آية ١ و ٢ والقارئ بصفر" ← سورة + مقطع + قارئ مع بعض
data class VoiceCommand(
    val surah: Surah? = null,
    val reciterIndex: Int? = null,
    val nextReciter: Boolean = false,
    val from: Int? = null,
    val to: Int? = null,
    val loop: Boolean? = null,
    val tajweed: Boolean? = null,
    val tasmee: Boolean = false,
    val zoom: Int = 0,
    val addAyah: Boolean = false,
    val pause: Boolean = false,
    val play: Boolean = false,
    // قراءة عدة سور: "من سورة الناس إلى الكافرون آية ٤" أو "الجزء كامل"
    val multiFrom: Surah? = null,
    val multiFromAyah: Int? = null,
    val multiTo: Surah? = null,
    val multiToAyah: Int? = null
) {
    val isMulti: Boolean get() = multiFrom != null && multiTo != null
    val understood: Boolean get() = this != VoiceCommand()
    val hasRange: Boolean get() = from != null || to != null
}

private val offWords = arrayOf("وقف", "بطل", "الغ", "شيل", "طف", "سكر", "بلاش", "بدون", "اقفل")

fun parseVoiceCommand(raw: String, current: Surah): VoiceCommand {
    // n: النص بعد توحيد الحروف، t: نفس النص لكن الأرقام المنطوقة صارت أرقام
    val n = normalizeArabic(raw).replace("صوره", "سوره").replace("صورت", "سورت")
    val t = wordsToDigits(n)
    val words = n.split(Regex("\\s+")).filter { it.isNotEmpty() }
    fun has(vararg w: String) = w.any { n.contains(it) }
    fun word(vararg w: String) = words.any { ww ->
        w.any { ww == it || ww == "و$it" || ww == "ب$it" || ww == "ل$it" || ww == "ال$it" }
    }

    // ===== السورة =====
    val surah = juzAmma
        .filter { s ->
            val key = normalizeArabic(s.name).removePrefix("ال")
            words.any { w -> w == key || (w.endsWith(key) && w.length <= key.length + 3) }
        }
        .maxByOrNull { it.name.length }
    val count = (surah ?: current).ayahCount

    // ===== عدة سور =====
    // نرتّب السور حسب مكانها في الجملة: أول سورة = البداية، والثانية = النهاية
    val tWords = t.split(Regex("\\s+")).filter { it.isNotEmpty() }
    fun surahAt(w: String) = juzAmma.filter { s ->
        val key = normalizeArabic(s.name).removePrefix("ال")
        w == key || (w.endsWith(key) && w.length <= key.length + 3)
    }.maxByOrNull { it.name.length }
    val found = mutableListOf<Pair<Int, Surah>>()
    tWords.forEachIndexed { i, w -> surahAt(w)?.let { s -> if (found.none { it.second == s }) found += i to s } }
    var multiFrom: Surah? = null
    var multiTo: Surah? = null
    var multiFromAyah: Int? = null
    var multiToAyah: Int? = null
    if ((has("الجزء", "جزء عم", "جزء عمه") || words.any { it == "جزء" }) && has("كامل", "كله", "كلها")) {
        val reverse = has("الناس الي", "من الناس", "عكس", "بالعكس", "من الاخر")
        multiFrom = if (reverse) juzAmma.last() else juzAmma.first()
        multiTo = if (reverse) juzAmma.first() else juzAmma.last()
        multiFromAyah = 1
        multiToAyah = multiTo.ayahCount
    } else if (found.size >= 2) {
        val (i1, s1) = found[0]
        val (i2, s2) = found[1]
        multiFrom = s1
        multiTo = s2
        val numsBetween = (i1 + 1 until i2).mapNotNull { tWords[it].toIntOrNull() }
        val numsAfter = (i2 + 1 until tWords.size).mapNotNull { tWords[it].toIntOrNull() }
        multiFromAyah = numsBetween.firstOrNull()?.coerceIn(1, s1.ayahCount) ?: 1
        multiToAyah = numsAfter.firstOrNull()?.coerceIn(1, s2.ayahCount) ?: s2.ayahCount
    }
    val isMulti = multiFrom != null

    // ===== القارئ =====
    var reciterIndex: Int? = null
    var nextReciter = false
    when {
        has("بصفر", "بصفار", "باصفر") -> reciterIndex = 1
        has("حذيفي", "حذافي", "حذيفه", "حذيف") -> reciterIndex = 2
        has("صبحي", "اسلام") -> reciterIndex = 0
        has("حصري", "الحصري", "المعلم", "معلم") -> reciterIndex = 3
        has("قارئ", "قاري", "الشيخ", "شيخ ثاني") && has("غير", "ثاني", "بعده", "التالي", "بدل") ->
            nextReciter = true
    }

    // ===== المقطع =====
    var from: Int? = null
    var to: Int? = null
    val half = (count + 1) / 2
    val secondPart = has("الثاني", "التاني", "الثانيه", "الاخير", "الاخر", "الباقي")
    when {
        word("نص", "نصف", "نصها", "نصفها", "النص", "النصف") -> {
            if (secondPart) { from = half + 1; to = count } else { from = 1; to = half }
        }
        word("ربع", "ربعها", "الربع") -> { from = 1; to = (count + 3) / 4 }
        word("ثلث", "ثلثها", "الثلث") -> { from = 1; to = (count + 2) / 3 }
        has("كامل", "كلها", "كله", "اولها لاخرها", "اولها الي اخرها", "من البدايه") -> { from = 1; to = count }
    }
    // من آية كذا إلى آية كذا
    Regex("من\\s*(?:الايه|ايه|الايات|ايات)?\\s*(?:رقم)?\\s*(\\d+)").find(t)?.let { from = it.groupValues[1].toInt() }
    Regex("(?:الي|لين|لحد|لغايه|حتي|لعند)\\s*(?:الايه|ايه)?\\s*(?:رقم)?\\s*(\\d+)").find(t)?.let { to = it.groupValues[1].toInt() }
    // "آية ١ و ٢" أو "الآية ٣"
    if (from == null && to == null && has("ايه", "ايات", "ايتين")) {
        val nums = Regex("\\d+").findAll(t).map { it.value.toInt() }.toList()
        if (nums.isNotEmpty()) { from = nums.min(); to = nums.max() }
    }
    if (from != null || to != null) {
        val f = (from ?: 1).coerceIn(1, count)
        val e = (to ?: maxOf(f, from ?: f)).coerceIn(f, count)
        from = f
        to = e
    }

    // ===== التجويد والتسميع والتكرار =====
    val tajweed: Boolean? = if (has("تجويد")) !has(*offWords) else null
    val tasmee = has("تسميع", "اختبرني", "سمع لي", "اختبار")
    val loopWord = has("كرر", "تكرار", "كررها", "عيد", "اعد", "عاود", "ردد")
    val loop: Boolean? = when {
        loopWord && has(*offWords) -> false
        loopWord -> true
        else -> null
    }

    // ===== التكبير =====
    val zoom = when {
        has("كبر", "وضح") -> 1
        has("صغر") -> -1
        else -> 0
    }

    // ===== زيادة آية =====
    val addAyah = !nextReciter && (
        has("زد", "زيد", "زود", "زيدني", "زودني", "اضف", "ضيف", "التاليه", "الجايه") ||
            (has("اللي بعدها", "الي بعدها") && has("ايه"))
        )

    // ===== إيقاف وتشغيل =====
    val pause = loop == null && tajweed == null &&
        (has("وقف", "ايقاف", "اسكت", "خلاص", "استني", "اصبر", "ستوب", "توقف") || word("بس", "قف"))
    val play = !pause && tajweed == null && !tasmee &&
        has("اقرا", "قراه", "شغل", "ابدا", "كمل", "واصل", "يلا", "تابع", "سمعني", "اسمع", "تلاوه")

    return VoiceCommand(
        surah = surah,
        reciterIndex = reciterIndex,
        nextReciter = nextReciter,
        from = from,
        to = to,
        loop = loop,
        tajweed = tajweed,
        tasmee = tasmee,
        zoom = zoom,
        addAyah = addAyah,
        pause = pause,
        play = play,
        multiFrom = multiFrom,
        multiFromAyah = multiFromAyah,
        multiTo = multiTo,
        multiToAyah = multiToAyah
    ).let { if (it.isMulti) it.copy(surah = null, from = null, to = null) else it }
}

// وصف قصير للي فهمه التطبيق، يطلع تحت الأزرار
fun describeCommand(c: VoiceCommand): String {
    val parts = mutableListOf<String>()
    if (c.isMulti) parts += "من ${c.multiFrom!!.name} ${arabicDigits(c.multiFromAyah ?: 1)} إلى ${c.multiTo!!.name} ${arabicDigits(c.multiToAyah ?: 1)}"
    c.surah?.let { parts += "سورة ${it.name}" }
    if (c.from != null && c.to != null) {
        parts += if (c.from == c.to) "آية ${arabicDigits(c.from)}"
        else "من ${arabicDigits(c.from)} إلى ${arabicDigits(c.to)}"
    }
    c.reciterIndex?.let { parts += reciters[it].name }
    if (c.nextReciter) parts += "القارئ التالي"
    c.loop?.let { parts += if (it) "تكرار" else "بدون تكرار" }
    c.tajweed?.let { parts += if (it) "تجويد" else "بدون تجويد" }
    if (c.tasmee) parts += "تسميع"
    if (c.zoom > 0) parts += "تكبير"
    if (c.zoom < 0) parts += "تصغير"
    if (c.addAyah) parts += "زيادة آية"
    if (c.pause) parts += "إيقاف"
    if (c.play) parts += "تشغيل"
    return parts.joinToString(" · ")
}
