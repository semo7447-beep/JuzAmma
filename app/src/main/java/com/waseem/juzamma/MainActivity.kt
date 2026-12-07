package com.waseem.juzamma

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.File

// الألوان
val Yellow = Color(0xFFFFD43B)
val Highlight = Color(0xFFA6E3A1) // أخضر لتحديد الآية اللي تنقرأ
val Cream = Color(0xFFFBF7EC)
val Paper = Color(0xFFFFFDF6)
val Ink = Color(0xFF2A2416)
val Muted = Color(0xFF6B5F45)
val Faded = Color(0xFFB3A888)
val Panel = Color(0xFF211C10)
val PanelSoft = Color(0xFF3A3220)
val PanelText = Color(0xFFFFF6D6)
val PanelMuted = Color(0xFFCDBF95)

class MainActivity : ComponentActivity() {
    private lateinit var player: ExoPlayer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        player = ExoPlayer.Builder(this).build()
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(
                    colorScheme = lightColorScheme(
                        primary = Yellow, onPrimary = Ink,
                        background = Cream, surface = Paper, onSurface = Ink
                    )
                ) {
                    AppScreen(player)
                }
            }
        }
    }

    override fun onDestroy() {
        player.release()
        super.onDestroy()
    }
}

// مشاركة التطبيق نفسه (ملف التثبيت) عبر الواتساب أو غيره
fun shareApp(context: Context) {
    try {
        val src = File(context.applicationInfo.sourceDir)
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val out = File(dir, "JuzAmma.apk")
        src.copyTo(out, overwrite = true)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", out)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "تطبيق جزء عم للحفظ والتكرار")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "شارك التطبيق"))
    } catch (e: Exception) {
        Toast.makeText(context, "تعذرت المشاركة", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun AppScreen(player: ExoPlayer) {
    val context = LocalContext.current

    var surah by remember { mutableStateOf(juzAmma.first { it.number == 83 }) }
    var reciter by remember { mutableStateOf(reciters[1]) }
    var ayat by remember { mutableStateOf<List<String>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var fontSize by remember { mutableFloatStateOf(26f) }
    var fromText by remember { mutableStateOf("1") }
    var toText by remember { mutableStateOf("5") }
    var loop by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(false) }
    var playingFrom by remember { mutableIntStateOf(0) }
    var currentIndex by remember { mutableIntStateOf(-1) }
    var playError by remember { mutableStateOf(false) }
    var surahMenu by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    var lastHeard by remember { mutableStateOf("") }

    LaunchedEffect(surah, reloadKey) {
        loading = true
        loadError = false
        ayat = try {
            loadAyat(surah.number)
        } catch (e: Exception) {
            loadError = true
            emptyList()
        }
        loading = false
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                currentIndex = player.currentMediaItemIndex
            }
            override fun onPlayerError(error: PlaybackException) {
                playError = true
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    val from = (fromText.toIntOrNull() ?: 1).coerceIn(1, surah.ayahCount)
    val to = (toText.toIntOrNull() ?: from).coerceIn(from, surah.ayahCount)
    val currentAyah = if (playingFrom > 0 && currentIndex >= 0) playingFrom + currentIndex else -1
    val whole = reciter.surahServer != null

    fun stopPlaying() {
        player.stop()
        player.clearMediaItems()
        playingFrom = 0
        currentIndex = -1
    }

    fun startPlaying() {
        playError = false
        val server = reciter.surahServer
        val items = if (server != null) {
            listOf(MediaItem.fromUri(surahUrl(server, surah.number)))
        } else {
            (from..to).map { MediaItem.fromUri(ayahUrl(reciter, surah.number, it)) }
        }
        player.setMediaItems(items)
        player.repeatMode = if (loop) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        player.prepare()
        player.play()
        playingFrom = if (server != null) -1 else from
        currentIndex = if (server != null) -1 else 0
    }

    fun addNextAyah() {
        if (whole || to >= surah.ayahCount) return
        val newTo = to + 1
        toText = newTo.toString()
        if (playingFrom > 0) {
            player.addMediaItem(MediaItem.fromUri(ayahUrl(reciter, surah.number, newTo)))
        }
    }

    fun onPlayPause() {
        if (isPlaying) {
            player.pause()
        } else if (player.playbackState == Player.STATE_READY && (
                (whole && playingFrom == -1 && player.mediaItemCount == 1) ||
                (!whole && playingFrom == from && player.mediaItemCount == to - from + 1))
        ) {
            player.play()
        } else {
            startPlaying()
        }
    }

    // ===== الأوامر الصوتية =====
    // يرجع true إذا فهم الأمر
    fun handleCommand(raw: String): Boolean {
        val t = wordsToDigits(normalizeArabic(raw))
        fun has(vararg words: String) = words.any { t.contains(it) }

        // اختيار سورة: "سورة الناس" أو "افتح الفلق"
        val surahMatch = juzAmma
            .filter { t.contains(normalizeArabic(it.name).removePrefix("ال")) }
            .maxByOrNull { it.name.length }
        if (surahMatch != null && (has("سوره", "افتح", "روح", "ودني") || t.trim().length <= 10)) {
            if (surahMatch != surah) {
                stopPlaying()
                surah = surahMatch
                fromText = "1"
                toText = minOf(5, surahMatch.ayahCount).toString()
            }
            return true
        }

        // من آية كذا إلى آية كذا
        var rangeSet = false
        Regex("من\\s*(?:الايه|ايه|ايات)?\\s*(?:رقم)?\\s*(\\d+)").find(t)?.let {
            fromText = it.groupValues[1]; rangeSet = true
        }
        Regex("(?:الي|لين|لحد|لغايه|حتي)\\s*(?:الايه|ايه)?\\s*(?:رقم)?\\s*(\\d+)").find(t)?.let {
            toText = it.groupValues[1]; rangeSet = true
        }

        val handled = when {
            // القارئ
            has("بصفر", "بصفار") -> { stopPlaying(); reciter = reciters[1]; true }
            has("حذيفي", "حذافي") -> { stopPlaying(); reciter = reciters[2]; true }
            has("صبحي", "اسلام") -> { stopPlaying(); reciter = reciters[0]; true }
            has("قارئ", "القاري", "قاري", "الشيخ", "شيخ ثاني") -> {
                stopPlaying()
                reciter = reciters[(reciters.indexOf(reciter) + 1) % reciters.size]
                true
            }
            // إيقاف التكرار
            has("تكرار", "كرر", "عيد") && has("وقف", "بطل", "الغ", "شيل", "طف", "سكر", "بلاش") -> {
                loop = false
                player.repeatMode = Player.REPEAT_MODE_OFF
                true
            }
            // زيادة آية
            has("زد", "زيد", "زود", "زودني", "زيدني", "اضف", "ضيف", "بعدها", "الي بعدها", "التاليه", "الجايه") -> {
                addNextAyah(); true
            }
            // التكرار
            has("كرر", "تكرار", "عيد", "اعد", "عاود", "رجع") -> {
                loop = true
                player.repeatMode = Player.REPEAT_MODE_ALL
                if (!isPlaying) startPlaying()
                true
            }
            // إيقاف القراءة
            has("وقف", "ايقاف", "اسكت", "خلاص", "استني", "اصبر", "ستوب", "بطل") ||
                t.split(" ").any { it == "بس" || it == "قف" } -> {
                player.pause(); true
            }
            // التكبير والتصغير
            has("كبر", "كبير", "اكبر", "وضح") -> { fontSize = (fontSize + 6f).coerceAtMost(72f); true }
            has("صغر", "صغير", "اصغر") -> { fontSize = (fontSize - 6f).coerceAtLeast(14f); true }
            // التشغيل
            has("شغل", "ابدا", "اقرا", "كمل", "واصل", "يلا", "تابع", "سمعني") -> { startPlaying(); true }
            else -> false
        }
        if (rangeSet && !handled && isPlaying) startPlaying()
        return handled || rangeSet
    }

    fun onSpeechResults(options: List<String>) {
        // نجرب كل الاحتمالات اللي سمعها لين نلقى أمر مفهوم
        val understood = options.firstOrNull { handleCommand(it) }
        lastHeard = if (understood != null) understood
        else "ما فهمت: ${options.firstOrNull() ?: ""}"
    }

    val onCommand by rememberUpdatedState<(List<String>) -> Unit> { onSpeechResults(it) }
    val recognizer = remember { SpeechRecognizer.createSpeechRecognizer(context) }
    DisposableEffect(recognizer) {
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { listening = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { listening = false }
            override fun onError(error: Int) {
                listening = false
                lastHeard = "ما سمعتك، اضغط الميكروفون وحاول مرة ثانية"
            }
            override fun onResults(results: Bundle?) {
                listening = false
                val options = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!options.isNullOrEmpty()) onCommand(options)
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        onDispose { recognizer.destroy() }
    }

    fun startListening() {
        if (player.isPlaying) player.volume = 0.2f
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-SA")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, "ar-SA")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        }
        recognizer.startListening(intent)
    }

    LaunchedEffect(listening) { if (!listening) player.volume = 1f }

    val micPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startListening()
        else lastHeard = "لازم تسمح للتطبيق باستخدام الميكروفون"
    }

    fun onMicClick() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) startListening() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Cream)
            .systemBarsPadding()
            .imePadding()
    ) {
        // الرأس: اختيار السورة + زر المشاركة
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) {
                TextButton(onClick = { surahMenu = true }) {
                    Column {
                        Text("سورة ${surah.name} ▾", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
                        Text("جزء عمّ · ${arabicDigits(surah.ayahCount)} آية", fontSize = 13.sp, color = Muted)
                    }
                }
                DropdownMenu(expanded = surahMenu, onDismissRequest = { surahMenu = false }) {
                    juzAmma.forEach { s ->
                        DropdownMenuItem(
                            text = { Text("${arabicDigits(s.number)}. ${s.name}") },
                            onClick = {
                                surahMenu = false
                                if (s != surah) {
                                    stopPlaying()
                                    surah = s
                                    fromText = "1"
                                    toText = minOf(5, s.ayahCount).toString()
                                }
                            }
                        )
                    }
                }
            }
            Button(
                onClick = { shareApp(context) },
                colors = ButtonDefaults.buttonColors(containerColor = Yellow, contentColor = Ink),
                shape = RoundedCornerShape(12.dp)
            ) { Text("مشاركة", fontWeight = FontWeight.Bold) }
        }

        // صندوق الآيات مع التكبير والتصغير
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Paper)
                .border(1.dp, Color(0xFFE8DDBE), RoundedCornerShape(20.dp))
        ) {
            Row(
                Modifier.fillMaxWidth().padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ZoomButton("+", Yellow) { fontSize = (fontSize + 4f).coerceAtMost(72f) }
                ZoomButton("−", Color(0xFFF1E9D2)) { fontSize = (fontSize - 4f).coerceAtLeast(14f) }
                Spacer(Modifier.weight(1f))
                Text("الحجم ${arabicDigits((fontSize / 26f * 100).toInt())}٪", color = Muted, fontSize = 14.sp)
            }
            HorizontalDivider(color = Color(0xFFEFE6CC))
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        // تكبير وتصغير بإصبعين
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                if (event.changes.size >= 2) {
                                    fontSize = (fontSize * event.calculateZoom()).coerceIn(14f, 72f)
                                    event.changes.forEach { it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                when {
                    loading -> CircularProgressIndicator(color = Yellow, modifier = Modifier.padding(40.dp))
                    loadError -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("تعذر تحميل السورة. تأكد من الإنترنت.", color = Ink)
                        TextButton(onClick = { reloadKey++ }) { Text("إعادة المحاولة", color = Muted) }
                    }
                    else -> {
                        val text = buildAnnotatedString {
                            ayat.forEachIndexed { i, t ->
                                val n = i + 1
                                val style = when {
                                    n == currentAyah -> SpanStyle(background = Highlight, color = Ink)
                                    whole || n in from..to -> SpanStyle(color = Ink)
                                    else -> SpanStyle(color = Faded)
                                }
                                withStyle(style) { append(t) }
                                withStyle(SpanStyle(color = Color(0xFFB08A10))) {
                                    append(" ﴿${arabicDigits(n)}﴾ ")
                                }
                            }
                        }
                        Text(
                            text,
                            fontSize = fontSize.sp,
                            lineHeight = (fontSize * 2f).sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // لوحة التشغيل
        Column(
            Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Panel)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // اختيار القارئ
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                reciters.forEach { r ->
                    val selected = r == reciter
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) Yellow else PanelSoft)
                            .clickableNoRipple {
                                if (r != reciter) {
                                    stopPlaying()
                                    reciter = r
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(r.name, color = if (selected) Ink else PanelText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }

            // من آية / إلى آية
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AyahField("من آية", fromText, !whole, Modifier.weight(1f)) { fromText = it }
                AyahField("إلى آية", toText, !whole, Modifier.weight(1f)) { toText = it }
            }
            if (whole) {
                Text(
                    "هذا القارئ يقرأ السورة كاملة، والتكرار يعيد السورة كلها",
                    color = PanelMuted, fontSize = 13.sp
                )
            }

            // تكرار بلا توقف + زد الآية التالية
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        loop = !loop
                        player.repeatMode = if (loop) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
                    },
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(2.dp, Yellow),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (loop) Yellow else Color.Transparent,
                        contentColor = if (loop) Ink else Yellow
                    )
                ) { Text(if (loop) "التكرار شغّال" else "تكرار", fontWeight = FontWeight.ExtraBold) }

                Button(
                    onClick = { addNextAyah() },
                    enabled = !whole,
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PanelSoft, contentColor = PanelText)
                ) { Text("+ زِد الآية التالية", fontWeight = FontWeight.Bold) }
            }

            if (lastHeard.isNotEmpty()) {
                Text("سمعت: $lastHeard", color = PanelMuted, fontSize = 13.sp)
            }

            // الحالة + أزرار التشغيل
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(if (listening) Yellow else PanelSoft)
                        .clickableNoRipple { onMicClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("🎤", fontSize = 22.sp)
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    when {
                        playError -> "تعذر التشغيل، تأكد من الإنترنت"
                        whole && loop -> "يكرر السورة كاملة حتى توقفه"
                        whole -> "يقرأ السورة كاملة مرة واحدة"
                        loop -> "يكرر ${arabicDigits(from)}–${arabicDigits(to)} حتى توقفه"
                        else -> "يقرأ ${arabicDigits(from)}–${arabicDigits(to)} مرة واحدة"
                    },
                    color = PanelMuted, fontSize = 13.sp, modifier = Modifier.weight(1f)
                )
                Box(
                    Modifier.size(46.dp).clip(CircleShape).background(PanelSoft).clickableNoRipple { stopPlaying() },
                    contentAlignment = Alignment.Center
                ) { Text("■", color = PanelText, fontSize = 18.sp) }
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.size(62.dp).clip(CircleShape).background(Yellow).clickableNoRipple { onPlayPause() },
                    contentAlignment = Alignment.Center
                ) { Text(if (isPlaying) "❚❚" else "▶", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
fun ZoomButton(label: String, bg: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(bg).clickableNoRipple(onClick),
        contentAlignment = Alignment.Center
    ) { Text(label, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Ink) }
}

@Composable
fun AyahField(label: String, value: String, enabled: Boolean, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        enabled = enabled,
        onValueChange = { v -> onChange(v.filter { it.isDigit() }.take(3)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
        textStyle = LocalTextStyle.current.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = PanelText, unfocusedTextColor = PanelText,
            focusedBorderColor = Yellow, unfocusedBorderColor = Color(0xFF5A4E2C),
            focusedLabelColor = Yellow, unfocusedLabelColor = PanelMuted,
            cursorColor = Yellow
        )
    )
}

fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.clickable(onClick = onClick)
