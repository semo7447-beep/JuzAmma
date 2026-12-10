package com.waseem.juzamma

import kotlin.math.max
import kotlin.math.min

// تقسيم تسجيل التسميع على الآيات.
// خدمة التعرّف ممكن تتأخر وتعطينا كذا آية مرة وحدة، فما نعتمد على وقت وصول النتيجة بس:
// ندوّر على السكتات (الوقفات بين الآيات) في الصوت ونقص عندها.
// rms: قوة الصوت لكل جزء (frameMs) من التسجيل
// done: الآيات اللي خلصت بالترتيب، مع وقت ما عرفنا إنها خلصت (ms)
// letters: عدد حروف كل آية، نستخدمه إذا ما لقينا سكتات كفاية
fun splitAyahs(
    rms: FloatArray,
    frameMs: Int,
    done: List<Pair<Int, Long>>,
    letters: Map<Int, Int>,
    totalMs: Long
): Map<Int, Pair<Long, Long>> {
    if (done.isEmpty() || rms.isEmpty()) return emptyMap()
    val sorted = rms.sorted()
    val noise = sorted[(sorted.size * 0.15).toInt().coerceIn(0, sorted.size - 1)]
    val loud = sorted[(sorted.size * 0.9).toInt().coerceIn(0, sorted.size - 1)]
    val thr = max(noise * 1.6f, noise + (loud - noise) * 0.18f)
    fun ms(f: Int) = f.toLong() * frameMs

    // السكتات: ١٦٠ms أو أكثر من الهدوء
    val silences = mutableListOf<Pair<Long, Long>>()
    var runStart = -1
    for (f in 0..rms.size) {
        val quiet = f < rms.size && rms[f] < thr
        if (quiet && runStart < 0) runStart = f
        if (!quiet && runStart >= 0) {
            if ((f - runStart) * frameMs >= 160) silences += ms(runStart) to ms(f)
            runStart = -1
        }
    }
    val firstLoud = rms.indexOfFirst { it >= thr }.let { if (it < 0) 0 else it }
    fun lastLoudBefore(t: Long): Long {
        var f = min(rms.size - 1, (t / frameMs).toInt())
        while (f > 0 && rms[f] < thr) f--
        return ms(f + 1)
    }

    // الآيات اللي خلصت مع بعض (نتيجة وحدة) تصير مجموعة وحدة
    val groups = mutableListOf<MutableList<Pair<Int, Long>>>()
    for (d in done) {
        val g = groups.lastOrNull()
        if (g != null && d.second - g.last().second < 700) g += d else groups += mutableListOf(d)
    }

    val out = LinkedHashMap<Int, Pair<Long, Long>>()
    var prevCut = max(0L, ms(firstLoud) - 250)
    groups.forEachIndexed { gi, g ->
        val isLast = gi == groups.size - 1
        val d = g.last().second
        val needed = if (isLast) g.size - 1 else g.size
        val winStart = prevCut + 400
        val winEnd = min(totalMs, d + 300)
        val cuts = silences
            .filter { (s, e) -> (s + e) / 2 in winStart..winEnd }
            .sortedByDescending { (s, e) -> e - s }
            .take(needed)
            .map { (s, e) -> (s + e) / 2 }
            .sorted()
            .toMutableList()
        val end = if (isLast) max(prevCut + 500, min(totalMs, lastLoudBefore(min(totalMs, d + 1200)) + 300)) else 0L
        if (cuts.size < needed) {
            // ما لقينا سكتات كفاية: نقسم على قد حروف كل آية
            cuts.clear()
            val spanEnd = if (isLast) end else max(prevCut + 500, d)
            val w = g.map { (letters[it.first] ?: 10).coerceAtLeast(1) }
            val total = w.sum().toFloat()
            var acc = 0
            for (k in 0 until g.size - 1) {
                acc += w[k]
                cuts += prevCut + ((spanEnd - prevCut) * (acc / total)).toLong()
            }
            if (!isLast) cuts += spanEnd
        }
        g.forEachIndexed { k, (ayah, _) ->
            val s = prevCut
            val e = if (k < cuts.size) cuts[k] else end
            out[ayah] = max(0L, s - 100) to min(totalMs, e + 100)
            prevCut = e
        }
    }
    return out
}
