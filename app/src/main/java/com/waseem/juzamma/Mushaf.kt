package com.waseem.juzamma

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

@Composable
fun MushafSurah(
    lines: List<MLine>,
    zoom: Float,
    look: (MWord) -> WordLook,
    basmalaLook: WordLook,
    lineYs: MutableMap<Int, Float>
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val width = maxWidth * zoom.coerceAtLeast(1f)
        // حجم الخط: أطول سطر في السورة يملأ العرض تقريبًا، مع فراغ بسيط بين الكلمات
        val widest = (lines.filter { !it.isHeader && !it.isBasmala }.maxOfOrNull { it.width } ?: 17f)
            .coerceAtLeast(12f)
        val fontPx = with(density) { width.toPx() } / (widest * 1.04f) * zoom.coerceAtMost(1f)
        val fontSp = with(density) { fontPx.toSp() }
        val lineH = with(density) { (fontPx * 1.8f).toDp() }
        val style = TextStyle(
            fontSize = fontSp,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        )
        Column(
            Modifier
                .then(if (zoom > 1f) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                .width(width),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            lines.forEachIndexed { i, line ->
                val rowMod = Modifier.onGloballyPositioned { lineYs[i] = it.positionInParent().y }
                when {
                    line.isHeader -> {
                        Box(rowMod.padding(top = 6.dp, bottom = 10.dp)) {
                            SurahHeaderFrame {
                                // اسم السورة بخط المصحف، بحجم أكبر وواضح
                                Text(
                                    line.words.first().text,
                                    fontFamily = QcfFonts["B"],
                                    style = style.copy(fontSize = fontSp * 1.6f),
                                    color = Ink
                                )
                            }
                        }
                    }
                    line.isBasmala -> {
                        Box(
                            rowMod
                                .height(lineH * 1.1f)
                                .background(basmalaLook.bg, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                line.words.first().text,
                                fontFamily = QcfFonts["S"],
                                style = style,
                                color = basmalaLook.color,
                                modifier = Modifier.wrapContentHeight(unbounded = true)
                            )
                        }
                    }
                    else -> {
                        val full = line.words.size >= 6
                        Row(
                            rowMod.fillMaxWidth().height(lineH),
                            horizontalArrangement = if (full) Arrangement.Start
                            else Arrangement.spacedBy(with(density) { (fontPx * 0.25f).toDp() }, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            line.words.forEach { w ->
                                val l = look(w)
                                // في السطر الكامل كل كلمة تاخذ مساحة على قد عرضها، فالتحديد الأخضر يصير متصل
                                val boxMod = if (full) Modifier.weight(w.adv.coerceAtLeast(0.1f)) else Modifier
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
