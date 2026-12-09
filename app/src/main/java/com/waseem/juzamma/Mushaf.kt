package com.waseem.juzamma

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import org.json.JSONArray

// ===== مصحف المدينة: خطوط صفحات مجمع الملك فهد (QCF) =====
// كل كلمة في المصحف حرف واحد في خط الصفحة، وتنرسم بنفس شكل المصحف المطبوع

val QcfFonts = mapOf(
    "45" to FontFamily(Font(R.font.qcf_45)),
    "46" to FontFamily(Font(R.font.qcf_46)),
    "47" to FontFamily(Font(R.font.qcf_47)),
    "B" to FontFamily(Font(R.font.qcf_bsml)),     // أسماء السور
    "S" to FontFamily(Font(R.font.qcf_basmala))   // البسملة
)

// type: w كلمة، e رقم آية، s اسم سورة، b بسملة، q علامة ربع
// adv: عرض الكلمة بالنسبة لحجم الخط
data class MWord(val code: Int, val font: String, val type: Char, val key: String, val pos: Int, val adv: Float) {
    val text: String get() = String(Character.toChars(code))
    val ayah: Int get() = key.substringAfter(':', "0").toIntOrNull() ?: 0
}

data class MLine(val words: List<MWord>) {
    val isHeader get() = words.firstOrNull()?.type == 's'
    val isBasmala get() = words.firstOrNull()?.type == 'b'
    val width: Float get() = words.sumOf { it.adv.toDouble() }.toFloat()
}

private var mushafCache: Map<Int, List<MLine>>? = null

// أسطر كل سورة من صفحات جزء عم
fun loadMushafLines(context: Context, surah: Int): List<MLine> {
    val all = mushafCache ?: run {
        val pages = JSONArray(context.assets.open("mushaf30.json").bufferedReader().use { it.readText() })
        val bySurah = mutableMapOf<Int, MutableList<MLine>>()
        var current = 0
        for (i in 0 until pages.length()) {
            val lines = pages.getJSONObject(i).getJSONArray("l")
            for (j in 0 until lines.length()) {
                val arr = lines.getJSONArray(j)
                val words = List(arr.length()) { k ->
                    val w = arr.getJSONArray(k)
                    MWord(w.getInt(0), w.getString(1), w.getString(2)[0], w.optString(3, ""), w.optInt(4, 0), w.optDouble(5, 0.6).toFloat())
                }
                if (words.isEmpty()) continue
                val first = words.first()
                current = when (first.type) {
                    's', 'b' -> first.key.toIntOrNull() ?: current
                    else -> words.firstOrNull { it.key.contains(':') }?.key?.substringBefore(':')?.toIntOrNull() ?: current
                }
                bySurah.getOrPut(current) { mutableListOf() } += MLine(words)
            }
        }
        bySurah.also { mushafCache = it }
    }
    return all[surah] ?: emptyList()
}

// كيف تنعرض كل كلمة: لونها وخلفيتها
data class WordLook(val color: Color, val bg: Color)

// سطر معروض: كلمات + هل يتوزع على عرض السطر كامل
data class MRow(val words: List<MWord>, val justify: Boolean, val centered: Boolean) {
    val isHeader get() = words.firstOrNull()?.type == 's'
    val isBasmala get() = words.firstOrNull()?.type == 'b'
}

// لما يكبر الخط: نعيد ترتيب كلمات المصحف في أسطر أقصر عشان تتسع الشاشة (بنفس خط المصحف)
fun reflowLines(lines: List<MLine>, widthEm: Float): List<MRow> {
    val out = mutableListOf<MRow>()
    val gap = 0.3f
    var row = mutableListOf<MWord>()
    var rowW = 0f
    fun flush(justify: Boolean) {
        if (row.isNotEmpty()) out += MRow(row, justify && row.size > 1, false)
        row = mutableListOf(); rowW = 0f
    }
    // الكلمة مع رقم الآية اللي بعدها تبقى مع بعض في نفس السطر
    val units = mutableListOf<List<MWord>>()
    fun flushUnits() {
        for (u in units) {
            val uw = u.sumOf { it.adv.toDouble() }.toFloat() + gap * (u.size - 1)
            if (row.isNotEmpty() && rowW + gap + uw > widthEm) flush(true)
            row.addAll(u)
            rowW += (if (rowW > 0f) gap else 0f) + uw
        }
        units.clear()
        flush(false)
    }
    for (line in lines) {
        if (line.isHeader || line.isBasmala) {
            flushUnits()
            out += MRow(line.words, false, true)
            continue
        }
        for (w in line.words) {
            if ((w.type == 'e' || w.type == 'q') && units.isNotEmpty()) {
                units[units.size - 1] = units.last() + w
            } else units += listOf(w)
        }
    }
    flushUnits()
    return out
}

@Composable
fun MushafSurah(
    lines: List<MLine>,
    scale: Float,
    look: (MWord) -> WordLook,
    basmalaLook: WordLook,
    ayahYs: MutableMap<Int, Float>,
    sizeLines: List<MLine> = lines // الأسطر اللي يتحسب منها حجم الخط (السورة كاملة)
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        // الحجم الأساسي: أطول سطر في السورة يملأ العرض (نفس أسطر المصحف بالضبط)
        val widest = (sizeLines.filter { !it.isHeader && !it.isBasmala }.maxOfOrNull { it.width } ?: 17f)
            .coerceAtLeast(12f)
        val fitPx = widthPx / (widest * 1.04f)
        val reflow = scale > 1.01f
        val fontPx = fitPx * scale.coerceAtLeast(1f)
        val rows = remember(lines, reflow, fontPx, widthPx) {
            if (!reflow) lines.map { MRow(it.words, it.words.size >= 6, it.isHeader || it.isBasmala || it.words.size < 6) }
            else reflowLines(lines, widthPx / fontPx * 0.98f)
        }
        // أول سطر لكل آية، عشان النزول التلقائي
        val firstRowOfAyah = remember(rows) {
            val m = mutableMapOf<Int, Int>()
            rows.forEachIndexed { i, r ->
                if (r.isBasmala) m.putIfAbsent(0, i)
                r.words.forEach { if (it.type == 'w') m.putIfAbsent(it.ayah, i) }
            }
            m.entries.groupBy({ it.value }, { it.key })
        }
        val fontSp = with(density) { fontPx.toSp() }
        val headerSp = with(density) { (fitPx * 1.6f).toSp() }
        val lineH = with(density) { (fontPx * 1.8f).toDp() }
        val gapDp = with(density) { (fontPx * 0.3f).toDp() }
        val style = TextStyle(
            fontSize = fontSp,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        )
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            rows.forEachIndexed { i, row ->
                val rowMod = Modifier.onGloballyPositioned { c ->
                    firstRowOfAyah[i]?.forEach { a -> ayahYs[a] = c.positionInParent().y }
                }
                when {
                    row.isHeader -> {
                        Box(rowMod.padding(top = 6.dp, bottom = 10.dp)) {
                            SurahHeaderFrame {
                                Text(
                                    row.words.first().text,
                                    fontFamily = QcfFonts["B"],
                                    style = style.copy(fontSize = headerSp),
                                    color = Ink
                                )
                            }
                        }
                    }
                    row.isBasmala -> {
                        Box(
                            rowMod
                                .height(lineH * 1.1f)
                                .background(basmalaLook.bg, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                row.words.first().text,
                                fontFamily = QcfFonts["S"],
                                style = style,
                                color = basmalaLook.color,
                                modifier = Modifier.wrapContentHeight(unbounded = true)
                            )
                        }
                    }
                    else -> {
                        Row(
                            rowMod.fillMaxWidth().height(lineH),
                            horizontalArrangement = when {
                                row.justify -> Arrangement.Start
                                row.centered -> Arrangement.spacedBy(gapDp, Alignment.CenterHorizontally)
                                else -> Arrangement.spacedBy(gapDp, Alignment.Start)
                            },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            row.words.forEach { w ->
                                val l = look(w)
                                // في السطر الكامل كل كلمة تاخذ مساحة على قد عرضها، فالتحديد الأخضر يصير متصل
                                val boxMod = if (row.justify) Modifier.weight(w.adv.coerceAtLeast(0.1f)) else Modifier
                                Box(
                                    boxMod.fillMaxHeight().background(l.bg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        w.text,
                                        fontFamily = QcfFonts[w.font],
                                        style = style,
                                        color = l.color,
                                        softWrap = false,
                                        maxLines = 1,
                                        modifier = Modifier.wrapContentHeight(unbounded = true)
                                            .wrapContentWidth(unbounded = true)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
