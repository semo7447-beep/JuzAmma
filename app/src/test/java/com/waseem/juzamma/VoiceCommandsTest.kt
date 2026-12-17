package com.waseem.juzamma

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCommandsTest {
    private val mutaffifin = juzAmma.first { it.number == 83 }
    private fun p(s: String) = parseVoiceCommand(s, mutaffifin)

    @Test fun surahRangeAndReciterTogether() {
        val c = p("سورة الناس آية 1 و 2 والقارئ بصفر")
        assertEquals(114, c.surah?.number)
        assertEquals(1, c.from); assertEquals(2, c.to)
        assertEquals(1, c.reciterIndex)
    }

    @Test fun surahRangeAndReciterWordsAndPicture() {
        val c = p("صورة الفلق من آية واحد إلى ثلاثة إسلام صبحي")
        assertEquals(113, c.surah?.number)
        assertEquals(1, c.from); assertEquals(3, c.to)
        assertEquals(0, c.reciterIndex)
    }

    @Test fun wholeSurah() {
        val c = p("اقرأ لي سورة الناس كاملة")
        assertEquals(114, c.surah?.number)
        assertEquals(1, c.from); assertEquals(6, c.to)
        assertTrue(c.play)
    }

    @Test fun firstHalf() {
        val c = p("اقرا لي سورة النبأ نصها")
        assertEquals(78, c.surah?.number)
        assertEquals(1, c.from); assertEquals(20, c.to)
    }

    @Test fun secondHalf() {
        val c = p("اقرأ النص الثاني من سورة النبأ")
        assertEquals(78, c.surah?.number)
        assertEquals(21, c.from); assertEquals(40, c.to)
    }

    @Test fun halfOfCurrentSurah() {
        val c = p("اقرأ نص السورة")
        assertNull(c.surah)
        assertEquals(1, c.from); assertEquals(18, c.to)
    }

    @Test fun fromToWords() {
        val c = p("من الآية خمسة إلى خمسة وعشرين")
        assertEquals(5, c.from); assertEquals(25, c.to)
    }

    @Test fun singleAyah() {
        val c = p("الآية ثلاثة")
        assertEquals(3, c.from); assertEquals(3, c.to)
    }

    @Test fun loopOnOff() {
        assertEquals(true, p("كرر").loop)
        val off = p("وقف التكرار")
        assertEquals(false, off.loop)
        assertFalse(off.pause)
    }

    @Test fun tajweedDoesNotPlay() {
        val c = p("شغل التجويد")
        assertEquals(true, c.tajweed)
        assertFalse(c.play)
        assertEquals(false, p("وقف التجويد").tajweed)
    }

    @Test fun nextReciter() {
        val c = p("غير القارئ")
        assertTrue(c.nextReciter)
        assertFalse(c.addAyah)
    }

    @Test fun addAyah() {
        assertTrue(p("زد آية").addAyah)
        assertTrue(p("زيدني الآية اللي بعدها").addAyah)
    }

    @Test fun pauseAndHudhaify() {
        assertTrue(p("وقف").pause)
        assertEquals(2, p("الحذيفي").reciterIndex)
    }

    @Test fun husaryTeacher() {
        assertEquals(3, p("الحصري المعلم").reciterIndex)
    }

    private fun words(vararg k: String) = k.mapIndexed { i, s -> TWord(1, i + 1, s, quranKey(s)) }

    @Test fun recitationFirstVersion() {
        val exp = words("قل", "اعوذ", "برب", "الناس")
        // الجهاز ما سمع "برب": نكمل
        assertNull(alignRecitation(exp, 0, "قل اعوذ الناس", true).errorAt)
        // كلمة ثانية: غلط ونوقف عندها
        assertEquals(1, alignRecitation(exp, 0, "قل يا ايها", true).errorAt)
    }

    @Test fun recitationCorrect() {
        val exp = words("الذين", "اذا", "اكتالوا", "علي", "الناس")
        val r = alignRecitation(exp, 0, "الذين إذا اكتالوا على الناس", true)
        assertNull(r.errorAt)
        assertEquals(5, r.matched)
    }

    @Test fun tajweedMarksStayWithLetter() {
        // "زَكَّىٰهَا": الألف الصغيرة ملوّنة لحالها، لازم تنضم للحرف اللي قبلها
        val segs = keepMarksWithLetters(listOf(Seg("زَكَّى", null), Seg("\u0670", 'n'), Seg("هَا", null)))
        segs.forEach { assertFalse(it.text.isNotEmpty() && Character.getType(it.text[0]) == Character.NON_SPACING_MARK.toInt()) }
        assertEquals("زَكَّىٰهَا", segs.joinToString("") { it.text })
    }

    @Test fun splitAyahsAtPauses() {
        // ٣ آيات خلصت مرة وحدة بعد ٦ ثواني، وبينها وقفات عند ٢ و٤ ثواني
        val rms = FloatArray(320) { f -> val t = f * 20; if (t in 1900..2300 || t in 3900..4300 || t < 200 || t > 6000) 50f else 3000f }
        val clips = splitAyahs(rms, 20, listOf(1 to 6100L, 2 to 6100L, 3 to 6150L), mapOf(1 to 10, 2 to 10, 3 to 10), 6400L)
        assertTrue(clips[1]!!.second in 1900L..2400L)
        assertTrue(clips[2]!!.first in 1900L..2400L && clips[2]!!.second in 3900L..4400L)
        assertTrue(clips[3]!!.first in 3900L..4400L)
    }

    @Test fun multiSurahNasToKafirun() {
        val nas = juzAmma.last()
        val kafirun = juzAmma.first { it.number == 109 }
        val order = multiOrder(nas, kafirun)
        assertEquals(listOf(114, 113, 112, 111, 110, 109), order.map { it.number })
        assertEquals(1 to 6, multiRangeFor(nas, nas, "1", kafirun, "2"))
        assertEquals(1 to 2, multiRangeFor(kafirun, nas, "1", kafirun, "2"))
    }

    @Test fun voiceMultiSurah() {
        val c = p("اقرأ من سورة الناس إلى الكافرون آية رقم أربعة")
        assertTrue(c.isMulti)
        assertEquals(114, c.multiFrom?.number)
        assertEquals(109, c.multiTo?.number)
        assertEquals(1, c.multiFromAyah)
        assertEquals(4, c.multiToAyah)
        assertNull(c.surah)
    }

    @Test fun voiceMultiSurahWhole() {
        val c = p("من الناس الى الكافرون")
        assertTrue(c.isMulti)
        assertEquals(6, c.multiToAyah)
    }

    @Test fun voiceWholeJuz() {
        val c = p("اقرأ جزء عم كامل")
        assertTrue(c.isMulti)
        assertEquals(78, c.multiFrom?.number)
        assertEquals(114, c.multiTo?.number)
    }

    @Test fun nonsenseNotUnderstood() {
        assertFalse(p("كيف حالك").understood)
    }
}
