package com.waseem.juzamma

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// إطار موحّد للنوافذ
@Composable
fun SheetDialog(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Column(
                Modifier
                    .fillMaxWidth(0.94f)
                    .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.88f).dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Paper)
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, fontSize = 22.sp, fontWeight = FontWeight.Black, color = Ink, modifier = Modifier.weight(1f))
                    SetChip("تم", true, onClose)
                }
                Spacer(Modifier.height(10.dp))
                content()
            }
        }
    }
}

@Composable
fun SmallBtn(label: String, strong: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (strong) Yellow else PaperSoftBtn)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) { Text(label, color = if (strong) InkDark else Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
}

// ===== خريطة حفظي =====
@Composable
fun HifzMapDialog(onClose: () -> Unit) {
    val c = LocalContext.current
    var ver by remember { mutableIntStateOf(0) }
    val st = remember(ver) { juzAmma.associate { it.number to Hifz.status(c, it.number) } }
    val full = st.values.count { it == 2 }
    val part = st.values.count { it == 1 }
    SheetDialog("خريطة حفظي", onClose) {
        Text(
            "حافظ ${arabicDigits(full)} من ${arabicDigits(juzAmma.size)} سورة" +
                if (part > 0) " · وجزء من ${arabicDigits(part)}" else "",
            color = Correct, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp
        )
        // شريط التقدّم
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(PaperSoftBtn)) {
            Box(Modifier.fillMaxWidth((full + part * 0.5f) / juzAmma.size).fillMaxHeight().background(Correct))
        }
        Text("حدد لكل سورة: حافظها، أو حافظ جزء منها. السور اللي تحفظها تدخل في «مراجعة اليوم»", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        juzAmma.forEach { s ->
            val v = st[s.number] ?: 0
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    (if (v == 2) "✓ " else if (v == 1) "◐ " else "○ ") + "${arabicDigits(s.number)}. ${s.name}",
                    color = if (v == 2) Correct else Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                    modifier = Modifier.weight(1f)
                )
                SmallBtn("ما حفظتها", v == 0) { Hifz.setStatus(c, s.number, 0); ver++ }
                Spacer(Modifier.width(4.dp))
                SmallBtn("جزء", v == 1) { Hifz.setStatus(c, s.number, 1); ver++ }
                Spacer(Modifier.width(4.dp))
                SmallBtn("حافظها", v == 2) { Hifz.setStatus(c, s.number, 2); ver++ }
            }
        }
    }
}

// ===== مراجعة اليوم =====
@Composable
fun ReviewDialog(onClose: () -> Unit, onTasmee: (Surah) -> Unit, onListen: (Surah) -> Unit) {
    val c = LocalContext.current
    var ver by remember { mutableIntStateOf(0) }
    val due = remember(ver) { Hifz.dueToday(c) }
    val later = remember(ver) {
        Hifz.memorized(c).filter { it !in due }.sortedBy { Hifz.dueAt(c, it.number) }
    }
    val fmt = remember { SimpleDateFormat("EEEE d MMMM", Locale("ar")) }
    SheetDialog("مراجعة اليوم", onClose) {
        if (Hifz.memorized(c).isEmpty()) {
            Text("ما حددت سور حافظها للحين. افتح «خريطة حفظي» وحدد السور اللي تحفظها، والتطبيق يرتّب لك مراجعتها", color = Muted, fontSize = 14.sp)
            return@SheetDialog
        }
        Text(
            if (due.isEmpty()) "ما شاء الله، ما عليك مراجعة اليوم ✓" else "عليك اليوم ${arabicDigits(due.size)} ${if (due.size > 2) "سور" else "سورة"}",
            color = if (due.isEmpty()) Correct else Ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp
        )
        Text("كل ما راجعت سورة، موعدها الجاي يبعد أكثر: بعد يوم، ثم ٣ أيام، ثم أسبوع، ثم أسبوعين، ثم شهر", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        due.forEach { s ->
            Column(
                Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(PaperSoftBtn).padding(10.dp)
            ) {
                Text("سورة ${s.name}", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallBtn("🎤 سمّعها", true) { onTasmee(s) }
                    SmallBtn("▶ اسمعها") { onListen(s) }
                    SmallBtn("✓ راجعتها") { Hifz.markReviewed(c, s.number); ver++ }
                }
            }
        }
        if (later.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("المراجعات الجاية", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            later.forEach { s ->
                Text("سورة ${s.name} · ${fmt.format(Date(Hifz.dueAt(c, s.number)))}", color = Muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 2.dp))
            }
        }
    }
}

// ===== أخطائي =====
@Composable
fun MistakesDialog(onClose: () -> Unit, onOpen: (Surah, Int) -> Unit) {
    val c = LocalContext.current
    var ver by remember { mutableIntStateOf(0) }
    val all = remember(ver) { MistakeLog.all(c) }
    // نجمع نفس الكلمة في نفس الآية مع بعض، والأكثر تكرار أول
    val groups = remember(all) {
        all.groupBy { Triple(it.surah, it.ayah, it.correct) }
            .map { (k, v) -> Triple(k, v.size, v.last()) }
            .sortedWith(compareByDescending<Triple<Triple<Int, Int, String>, Int, SavedMistake>> { it.second }.thenByDescending { it.third.time })
    }
    var confirm by remember { mutableStateOf(false) }
    SheetDialog("أخطائي في التسميع", onClose) {
        if (all.isEmpty()) {
            Text("ما فيه أخطاء محفوظة. كل غلط في التسميع ينحفظ هنا عشان تعرف الكلمات اللي تغلط فيها كثير", color = Muted, fontSize = 14.sp)
            return@SheetDialog
        }
        Text("${arabicDigits(all.size)} غلط في ${arabicDigits(groups.size)} كلمة · الأكثر تكرار أول", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        groups.take(150).forEach { (k, n, last) ->
            val s = juzAmma.firstOrNull { it.number == k.first } ?: return@forEach
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(10.dp)).background(PaperSoftBtn)
                    .clickable { onOpen(s, k.second) }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "سورة ${s.name} · ${if (k.second == 0) "البسملة" else "آية ${arabicDigits(k.second)}"}",
                        color = Muted, fontSize = 12.sp
                    )
                    Text(k.third, fontFamily = QuranFont, fontSize = 22.sp, color = Correct)
                    if (last.said.isNotEmpty()) Text("قلت «${last.said}»", color = Wrong, fontSize = 13.sp)
                }
                Text("×${arabicDigits(n)}", color = if (n > 1) Wrong else Muted, fontWeight = FontWeight.Black, fontSize = 18.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        if (!confirm) SmallBtn("مسح كل الأخطاء") { confirm = true }
        else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("أكيد تمسحها؟", color = Wrong, fontWeight = FontWeight.Bold)
            SmallBtn("نعم امسح", true) { MistakeLog.clear(c); confirm = false; ver++ }
            SmallBtn("لا") { confirm = false }
        }
    }
}
