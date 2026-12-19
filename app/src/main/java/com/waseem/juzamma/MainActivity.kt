package com.waseem.juzamma

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.File

// الألوان
val Yellow = Color(0xFFFFD43B)
val Highlight: Color get() = if (AppTheme.dark) Color(0xFF2E5B35) else Color(0xFFA6E3A1) // أخضر لتحديد الآية اللي تنقرأ
val Cream: Color get() = if (AppTheme.dark) Color(0xFF13100A) else Color(0xFFFBF7EC)
val Paper: Color get() = if (AppTheme.dark) Color(0xFF1D1911) else Color(0xFFFFFDF6)
val Ink: Color get() = if (AppTheme.dark) Color(0xFFF4ECD4) else Color(0xFF2A2416)
val Muted: Color get() = if (AppTheme.dark) Color(0xFFBDB190) else Color(0xFF6B5F45)
val Faded: Color get() = if (AppTheme.dark) Color(0xFF6F6650) else Color(0xFFB3A888)
val Gold = Color(0xFFB08A10)
val Frame = Color(0xFFC9B68A)
val Panel = Color(0xFF211C10)
val PanelSoft = Color(0xFF3A3220)
val PanelText = Color(0xFFFFF6D6)
val PanelMuted = Color(0xFFCDBF95)
val Correct: Color get() = if (AppTheme.dark) Color(0xFF6CCB7C) else Color(0xFF1E7B34)
val PaperSoftBtn: Color get() = if (AppTheme.dark) Color(0xFF2E281B) else Color(0xFFF1E9D2)
// كتابة غامقة ثابتة فوق الأزرار الصفراء
val InkDark = Color(0xFF2A2416)
val Wrong: Color get() = if (AppTheme.dark) Color(0xFFFF7A7A) else Color(0xFFC62828)

// خط مصحف المدينة (مجمع الملك فهد)
val QuranFont = FontFamily(Font(R.font.hafs))
// خط نص التجويد (يتعامل صح مع طريقة كتابة الحركات في نص التجويد)
val TajweedFont = FontFamily(Font(R.font.amiri_quran))

class MainActivity : ComponentActivity() {
    private lateinit var player: ExoPlayer
    private var controller: com.google.common.util.concurrent.ListenableFuture<androidx.media3.session.MediaController>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        player = PlayerHolder.get(this)
        OfflineAudio.init(this)
        AppTheme.mode = getSharedPreferences("settings", MODE_PRIVATE).getInt("theme", 0)
        val openReview = intent?.getBooleanExtra("openReview", false) == true
        // نربط الشاشة بخدمة التشغيل في الخلفية (عشان يكمل مع قفل الشاشة ويظهر في الإشعار والسيارة)
        controller = androidx.media3.session.MediaController.Builder(
            this, androidx.media3.session.SessionToken(this, android.content.ComponentName(this, PlaybackService::class.java))
        ).buildAsync()
        // إشعار التشغيل يحتاج إذن في أندرويد ١٣ وأحدث
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
        }
        setContent {
            // بعض الجوالات مكبّرين الخط من الإعدادات، نحدّه عشان الأزرار ما تغطي الآيات
            val d = LocalDensity.current
            AppTheme.systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides Density(d.density, minOf(d.fontScale, 1.1f))
            ) {
                MaterialTheme(
                    colorScheme = lightColorScheme(
                        primary = Yellow, onPrimary = InkDark,
                        background = Cream, surface = Paper, onSurface = Ink
                    )
                ) {
                    AppScreen(player, openReview)
                }
            }
        }
    }

    override fun onDestroy() {
        // ما نوقف المشغّل: لو كان يقرأ يكمل في الخلفية
        controller?.let { androidx.media3.session.MediaController.releaseFuture(it) }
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
fun AppScreen(player: ExoPlayer, openReview: Boolean = false) {
    val context = LocalContext.current

    // الإعدادات تنحفظ في الجوال
    val prefs = remember { context.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    var startLast by remember { mutableStateOf(prefs.getBoolean("startLast", false)) }
    var showSettings by remember { mutableStateOf(false) }
    // نوافذ: "hifz" خريطة حفظي، "review" مراجعة اليوم، "mistakes" أخطائي
    var featureDialog by remember { mutableStateOf(if (openReview) "review" else "") }
    var speed by remember { mutableFloatStateOf(prefs.getFloat("speed", 1f)) }
    var ayahRepeat by remember { mutableIntStateOf(prefs.getInt("ayahRepeat", 1)) }
    var themeMode by remember { mutableIntStateOf(prefs.getInt("theme", 0)) }
    var remind by remember { mutableStateOf(prefs.getBoolean("remind", false)) }
    var remindH by remember { mutableIntStateOf(prefs.getInt("remindH", 20)) }
    var hideOnly by remember { mutableStateOf(false) } // وضع الإخفاء: الآيات مخفية وتكشفها بنفسك
    var voiceSearch by remember { mutableStateOf(false) }
    var sleepEnd by remember { mutableLongStateOf(0L) } // مؤقت الإيقاف
    var surah by remember {
        mutableStateOf(
            (if (startLast) juzAmma.firstOrNull { it.number == prefs.getInt("lastSurah", 114) } else null)
                ?: juzAmma.first { it.number == 114 }
        )
    }
    var reciter by remember { mutableStateOf(reciters.getOrElse(prefs.getInt("reciter", 1)) { reciters[1] }) }
    var ayat by remember { mutableStateOf<List<Ayah>>(emptyList()) }
    var tajSegs by remember { mutableStateOf<List<List<Seg>>?>(null) }
    var tajError by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var panelOpen by remember { mutableStateOf(true) }
    var fontSize by remember { mutableFloatStateOf(prefs.getFloat("fontSize", 26f)) }
    var fromText by remember { mutableStateOf("1") }
    var toText by remember { mutableStateOf(surah.ayahCount.toString()) } // السورة كاملة افتراضيًا
    var loop by remember { mutableStateOf(prefs.getBoolean("loop", true)) }
    var tajweed by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var playingKey by remember { mutableStateOf("") }
    var currentAyah by remember { mutableIntStateOf(-1) } // 0 = البسملة
    var playError by remember { mutableStateOf(false) }
    var surahMenu by remember { mutableStateOf(false) }

    // ===== قراءة عدة سور: من سورة/آية إلى سورة/آية، أو الجزء كامل =====
    var multiOn by remember { mutableStateOf(false) }
    var mFromSurah by remember { mutableStateOf(juzAmma.last()) }        // الناس
    var mFromAyah by remember { mutableStateOf("1") }
    var mToSurah by remember { mutableStateOf(juzAmma.first { it.number == 109 }) } // الكافرون
    var mToAyah by remember { mutableStateOf("6") } // السورة كاملة
    var announce by remember { mutableStateOf(prefs.getBoolean("announce", true)) } // يقول اسم السورة قبل ما يبدأها
    var preparing by remember { mutableStateOf(false) }

    // ===== التسميع بالتجويد: تسجّل الآية بصوتك، وبعدها تسمع صوتك ثم صوت الشيخ =====
    var tjOn by remember { mutableStateOf(false) }
    var tjAyah by remember { mutableIntStateOf(1) }       // ٠ = البسملة
    var tjRecording by remember { mutableStateOf(false) }
    var tjHasRec by remember { mutableStateOf(false) }
    var nowPlayingId by remember { mutableStateOf("") }
    LaunchedEffect(speed) { player.setPlaybackSpeed(speed) }
    LaunchedEffect(themeMode) { AppTheme.mode = themeMode }
    LaunchedEffect(reciter, fontSize, loop, announce, surah, startLast, speed, ayahRepeat, themeMode, remind, remindH) {
        prefs.edit()
            .putFloat("speed", speed)
            .putInt("ayahRepeat", ayahRepeat)
            .putInt("theme", themeMode)
            .putBoolean("remind", remind)
            .putInt("remindH", remindH)
            .putInt("remindM", 0)
            .putInt("reciter", reciters.indexOf(reciter).coerceAtLeast(0))
            .putFloat("fontSize", fontSize)
            .putBoolean("loop", loop)
            .putBoolean("announce", announce)
            .putInt("lastSurah", surah.number)
            .putBoolean("startLast", startLast)
            .apply()
    }
    // مؤقت الإيقاف: يوقف القراءة بعد الوقت اللي اخترته
    LaunchedEffect(sleepEnd) {
        if (sleepEnd > 0) {
            delay(maxOf(0L, sleepEnd - System.currentTimeMillis()))
            player.pause()
            sleepEnd = 0L
        }
    }
    // شريط التشغيل تحت: مكان القراءة وعنوانها
    var posMs by remember { mutableLongStateOf(0L) }
    var durMs by remember { mutableLongStateOf(0L) }
    var nowTitle by remember { mutableStateOf("") }
    var itemIndex by remember { mutableIntStateOf(0) }
    var itemCount by remember { mutableIntStateOf(0) }   // "tjyou" صوتك، "tjsheikh" الشيخ
    val scope = rememberCoroutineScope()
    var listening by remember { mutableStateOf(false) }
    var lastHeard by remember { mutableStateOf("") }

    // حالة التسميع
    var tasmeeOn by remember { mutableStateOf(false) }
    // تسميع عدة سور: السور الجاية بعد الحالية (سورة، من آية، إلى آية)
    var tasmeeQueue by remember { mutableStateOf<List<Triple<Surah, Int, Int>>>(emptyList()) }
    var tasmeeTotal by remember { mutableIntStateOf(1) }
    var tasmeeTitle by remember { mutableStateOf("") }
    var tasmeeWords by remember { mutableStateOf<List<TWord>>(emptyList()) }
    var tasmeeMatched by remember { mutableIntStateOf(0) }
    var tasmeeStart by remember { mutableIntStateOf(0) }
    var tasmeeErrorAt by remember { mutableStateOf<Int?>(null) }
    var tasmeeWrong by remember { mutableStateOf("") }
    var tasmeeSpoken by remember { mutableStateOf("") }
    var tasmeeRetries by remember { mutableIntStateOf(0) }
    var speakingWord by remember { mutableStateOf(false) }
    var tasmeePaused by remember { mutableStateOf(false) }

    // ===== تسجيل صوتك أثناء التسميع =====
    val recHolder = remember { arrayOfNulls<TasmeeRecorder>(1) }
    // الجلسة الحالية بدأت تلقائيًا بعد ما خلصت اللي قبلها (مو بعد غلط أو أول التسميع)
    val autoSession = remember { booleanArrayOf(false) }
    var recFileIndex by remember { mutableIntStateOf(0) }
    var recOk by remember { mutableStateOf(false) }          // التسجيل شغّال مع التسميع
    var recNote by remember { mutableStateOf("") }
    // لكل آية: رقم ملف التسجيل، وبداية ونهاية صوتك فيه
    val ayahClips = remember { mutableStateMapOf<Int, Triple<Int, Long, Long>>() }
    var lastBoundaryMs by remember { mutableLongStateOf(0L) }
    // الآيات اللي خلصت في ملف التسجيل الحالي، ومتى عرفنا (نقسم عليها التسجيل لما يوقف)
    val ayahDone = remember { mutableListOf<Pair<Int, Long>>() }
    var playAyah by remember { mutableIntStateOf(-1) }      // الآية اللي تسمع صوتك أو الشيخ فيها
    // سجل أخطاء التسميع: كل كلمة غلطت فيها، وش قلت، والصحيح
    val tasmeeMistakes = remember { mutableStateListOf<Mistake>() }

    // نص المصحف من داخل التطبيق، ما يحتاج إنترنت
    var mushafLines by remember { mutableStateOf<List<MLine>>(emptyList()) }
    LaunchedEffect(surah) {
        ayat = loadLocalSurah(context, surah.number)
        mushafLines = loadMushafLines(context, surah.number)
    }
    // ألوان التجويد تنزل من الإنترنت لما تشغّل زر التجويد
    LaunchedEffect(surah, tajweed, reloadKey) {
        tajSegs = null
        tajError = false
        if (tajweed) {
            tajSegs = try { loadTajweed(surah.number) } catch (e: Exception) { tajError = true; null }
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                val id = item?.mediaId ?: ""
                nowPlayingId = id
                if (id.contains(':')) {
                    // قراءة عدة سور: نعرض السورة اللي تنقرأ الحين
                    val sn = id.substringBefore(':').toIntOrNull() ?: 0
                    val a = id.substringAfter(':').toIntOrNull() ?: -1
                    juzAmma.firstOrNull { it.number == sn }?.let { ns ->
                        if (ns != surah) {
                            surah = ns
                            val (f, t) = multiRangeFor(ns, mFromSurah, mFromAyah, mToSurah, mToAyah)
                            fromText = f.toString(); toText = t.toString()
                        }
                    }
                    currentAyah = if (a >= 0) a else -1
                } else {
                    currentAyah = id.toIntOrNull() ?: -1
                }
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
    val whole = reciter.surahServer != null

    // إسلام صبحي عنده السورة كاملة في ملف واحد بدون توقيت للآيات،
    // فنحدد الآية تقريبيًا حسب مكان التشغيل وطول كل آية (عدد حروفها)
    LaunchedEffect(isPlaying, whole, surah, ayat) {
        if (!whole || !isPlaying || ayat.isEmpty()) return@LaunchedEffect
        val weights = listOf(19f) + ayat.map { a -> a.keys.sumOf { it.length }.toFloat().coerceAtLeast(3f) }
        val total = weights.sum()
        while (true) {
            val dur = player.duration
            if (dur > 0) {
                val frac = player.currentPosition.toFloat() / dur * total
                var acc = 0f
                var idx = weights.size - 1
                for ((i, w) in weights.withIndex()) {
                    acc += w
                    if (frac < acc) { idx = i; break }
                }
                currentAyah = idx // ٠ = البسملة، ١ = الآية الأولى ...
            }
            kotlinx.coroutines.delay(300)
        }
    }
    val rangeKey = "${reciter.name}|${surah.number}|$from|$to"

    fun ayahItem(n: Int, r: Reciter = reciter, s: Surah = surah): MediaItem =
        MediaItem.Builder().setUri(ayahUrl(r, s.number, n)).setMediaId(n.toString())
            .quranInfo("سورة ${s.name} · آية ${arabicDigits(n)}", r.name).build()

    fun stopPlaying() {
        player.stop()
        player.clearMediaItems()
        playingKey = ""
        currentAyah = -1
    }

    // نمرر القيم مباشرة عشان الأمر الصوتي يقدر يغيّر السورة والقارئ والمقطع ويشغّل في نفس اللحظة
    fun startPlaying(
        r: Reciter = reciter, s: Surah = surah, f: Int = from, t: Int = to, repeat: Boolean = loop
    ) {
        playError = false
        val server = r.surahServer
        val items = if (server != null) {
            listOf(MediaItem.Builder().setUri(surahUrl(server, s.number)).setMediaId("-1")
                .quranInfo("سورة ${s.name}", r.name).build())
        } else {
            val list = mutableListOf<MediaItem>()
            if (f == 1) {
                // البسملة قبل الآية الأولى
                list += MediaItem.Builder().setUri(ayahUrl(r, 1, 1)).setMediaId("0")
                    .quranInfo("سورة ${s.name} · البسملة", r.name).build()
            }
            // كل آية تتكرر عدد المرات اللي اخترته قبل ما ينتقل للي بعدها
            (f..t).forEach { a -> repeat(ayahRepeat.coerceAtLeast(1)) { list += ayahItem(a, r, s) } }
            list
        }
        player.setMediaItems(items)
        player.repeatMode = if (repeat) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        player.prepare()
        player.play()
        playingKey = "${r.name}|${s.number}|$f|$t"
    }

    fun addNextAyah() {
        if (whole || to >= surah.ayahCount) return
        val newTo = to + 1
        toText = newTo.toString()
        if (playingKey == rangeKey) {
            player.addMediaItem(ayahItem(newTo))
            playingKey = "${reciter.name}|${surah.number}|$from|$newTo"
        }
    }

    // صوت يقول اسم السورة (من محرك النطق في الجوال)
    val tts = remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale("ar")
                // نختار أوضح صوت عربي في الجوال (الأعلى جودة، ويفضّل صوت قوقل الطبيعي اللي يشتغل بالنت)
                try {
                    engine?.voices?.filter { it.locale.language == "ar" && !it.features.contains("notInstalled") }
                        ?.maxWithOrNull(compareBy({ it.quality }, { it.isNetworkConnectionRequired }))
                        ?.let { engine?.voice = it }
                } catch (e: Exception) { }
                engine?.setSpeechRate(0.85f)
                tts.value = engine
            }
        }
        onDispose { engine?.shutdown() }
    }

    val multiKey = "multi|${reciter.name}|${mFromSurah.number}|$mFromAyah|${mToSurah.number}|$mToAyah|$announce"

    fun startMulti() {
        if (preparing) return
        preparing = true
        playError = false
        stopPlaying()
        scope.launch {
            val order = multiOrder(mFromSurah, mToSurah)
            val items = mutableListOf<MediaItem>()
            for (s in order) {
                val (f, t) = multiRangeFor(s, mFromSurah, mFromAyah, mToSurah, mToAyah)
                if (announce) {
                    synthSurahName(context, tts.value, s)?.let {
                        items += MediaItem.Builder().setUri(android.net.Uri.fromFile(it)).setMediaId("${s.number}:-2")
                            .quranInfo("سورة ${s.name}", reciter.name).build()
                    }
                }
                val server = reciter.surahServer
                if (server != null) {
                    items += MediaItem.Builder().setUri(surahUrl(server, s.number)).setMediaId("${s.number}:-1")
                        .quranInfo("سورة ${s.name}", reciter.name).build()
                } else {
                    if (f == 1) items += MediaItem.Builder().setUri(ayahUrl(reciter, 1, 1)).setMediaId("${s.number}:0")
                        .quranInfo("سورة ${s.name} · البسملة", reciter.name).build()
                    for (a in f..t) repeat(ayahRepeat.coerceAtLeast(1)) {
                        items += MediaItem.Builder().setUri(ayahUrl(reciter, s.number, a)).setMediaId("${s.number}:$a")
                            .quranInfo("سورة ${s.name} · آية ${arabicDigits(a)}", reciter.name).build()
                    }
                }
            }
            // إذا بدأ التسميع وهو يجهّز، ما نشغّل القارئ
            if (tasmeeOn || tjOn) { preparing = false; return@launch }
            player.setMediaItems(items)
            player.repeatMode = if (loop) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
            player.prepare()
            player.play()
            playingKey = multiKey
            preparing = false
        }
    }

    fun onPlayPause() {
        if (isPlaying) {
            player.pause()
        } else if (multiOn) {
            if (playingKey == multiKey && player.playbackState == Player.STATE_READY) player.play() else startMulti()
        } else if (playingKey == rangeKey && player.playbackState == Player.STATE_READY) {
            player.play()
        } else {
            startPlaying()
        }
    }

    fun changeSurah(s: Surah) {
        if (s == surah) return
        stopPlaying()
        tasmeeOn = false
        surah = s
        fromText = "1"
        toText = s.ayahCount.toString() // السورة الجديدة تبدأ كاملة
    }

    val recognizer = remember { SpeechRecognizer.createSpeechRecognizer(context) }

    fun listenIntent(partial: Boolean) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-SA")
        putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, "ar-SA")
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        if (partial) {
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 4000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 4000L)
        }
    }

    // ===== التسميع =====
    fun recFile(i: Int) = File(File(context.cacheDir, "tasmee").apply { mkdirs() }, "session_$i.wav")

    fun stopRecorder() {
        val r = recHolder[0] ?: return
        r.stop()
        recHolder[0] = null
        // نقسم التسجيل على الآيات عند الوقفات
        if (ayahDone.isNotEmpty()) {
            val letters = tasmeeWords.groupBy { it.ayah }.mapValues { (_, ws) -> ws.sumOf { it.key.length } }
            splitAyahs(r.rms(), TasmeeRecorder.FRAME_MS, ayahDone.toList(), letters, r.positionMs)
                .forEach { (a, se) -> ayahClips[a] = Triple(recFileIndex, se.first, se.second) }
            ayahDone.clear()
        }
    }

    fun startRecorder() {
        // التسميع مثل أول نسخة: بدون تسجيل صوت (الميكروفون كله لخدمة التعرّف)
        recOk = false
        if (true) return
        if (!TasmeeRecorder.supported) { recOk = false; recNote = "تسجيل صوتك يحتاج أندرويد ١٣ أو أحدث"; return }
        stopRecorder()
        ayahDone.clear()
        recFileIndex++
        val r = TasmeeRecorder(recFile(recFileIndex))
        if (r.start()) { recHolder[0] = r; recOk = true; lastBoundaryMs = 0L }
        else { recOk = false; recNote = "تعذر تشغيل التسجيل" }
    }


    // preroll = نرجع نسمع بعد ما خلصت جلسة: ناخذ معها الكلام اللي قلته وهي تجهّز
    fun listenTasmee(preroll: Boolean = false) {
        if (tasmeePaused) return // موقوف مؤقتًا: ما نسمع لين تضغط متابعة
        autoSession[0] = preroll
        val intent = listenIntent(partial = true)
        val r = recHolder[0]
        if (recOk && r != null && android.os.Build.VERSION.SDK_INT >= 33) {
            // نعطي خدمة التعرّف نفس صوت التسجيل
            r.newPipe(preroll)?.let { pfd ->
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pfd)
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, android.media.AudioFormat.ENCODING_PCM_16BIT)
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, TasmeeRecorder.RATE)
            }
        }
        recognizer.startListening(intent)
    }

    // مشغل صغير لصوت الكلمة الصحيحة لما تغلط
    val wordPlayer = remember { ExoPlayer.Builder(context).build() }
    val pendingWordUrls = remember { mutableListOf<String>() }

    fun resumeAfterWord() {
        speakingWord = false
        if (tasmeeOn) {
            // يرجع يسمعك من الكلمة اللي غلطت فيها، بدون ما تضغط شي
            tasmeeStart = tasmeeErrorAt ?: tasmeeMatched
            tasmeeRetries = 0
            listenTasmee()
        }
    }

    fun playNextWordUrl() {
        if (pendingWordUrls.isEmpty()) { resumeAfterWord(); return }
        wordPlayer.setMediaItem(MediaItem.fromUri(pendingWordUrls.removeAt(0)))
        wordPlayer.prepare()
        wordPlayer.play()
    }

    val onWordEnded by rememberUpdatedState<() -> Unit> { resumeAfterWord() }
    val onWordFailed by rememberUpdatedState<() -> Unit> { playNextWordUrl() }
    DisposableEffect(wordPlayer) {
        val l = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) onWordEnded()
            }
            override fun onPlayerError(error: PlaybackException) { onWordFailed() }
        }
        wordPlayer.addListener(l)
        onDispose { wordPlayer.release() }
    }

    fun sayCorrectWord(i: Int) {
        val w = tasmeeWords.getOrNull(i) ?: return
        recognizer.cancel()
        listening = false
        speakingWord = true
        pendingWordUrls.clear()
        // صوت الكلمة نفسها، وإذا ما توفر نسمّعك الآية كاملة بصوت الحصري المعلّم
        if (w.ayah == 0) {
            // كلمات البسملة من أول الفاتحة
            pendingWordUrls += wordAudioUrls(1, 1, w.word)
            pendingWordUrls += ayahUrl(reciters[3], 1, 1)
        } else {
            pendingWordUrls += wordAudioUrls(surah.number, w.ayah, w.word)
            pendingWordUrls += ayahUrl(reciters[3], surah.number, w.ayah)
        }
        playNextWordUrl()
    }

    fun startTasmee(f: Int = from, t: Int = to, keepLog: Boolean = false, label: String? = null, listen: Boolean = true) {
        if (ayat.isEmpty()) return
        hideOnly = !listen
        player.pause()
        tasmeeTitle = label ?: "تسميع من آية ${arabicDigits(f)} إلى ${arabicDigits(t)}"
        if (label == null) { tasmeeQueue = emptyList(); tasmeeTotal = 1 }
        recognizer.cancel()
        wordPlayer.stop()
        speakingWord = false
        stopPlaying()
        // إذا بدأ من أول السورة، التسميع يبدأ بالبسملة (آية رقم ٠ عندنا)
        val basmala = if (f == 1) {
            BASMALA.split(" ").zip(listOf("بسم", "الله", "الرحمن", "الرحيم"))
                .mapIndexed { i, (w, k) -> TWord(0, i + 1, w, quranKey(k)) }
        } else emptyList()
        tasmeeWords = basmala + ayat.filter { it.number in f..t }.flatMap { a ->
            a.words.mapIndexed { i, w -> TWord(a.number, i + 1, w, a.keys.getOrElse(i) { quranKey(w) }) }
                .filter { it.key.isNotEmpty() }
        }
        tasmeeMatched = 0
        tasmeeStart = 0
        tasmeeErrorAt = null
        tasmeeWrong = ""
        tasmeeSpoken = ""
        tasmeeRetries = 0
        tasmeePaused = false
        if (!keepLog) tasmeeMistakes.clear()
        ayahClips.clear()
        playAyah = -1
        recNote = ""
        tasmeeOn = true
        if (!listen) {
            // وضع الإخفاء: بدون استماع، والبسملة ظاهرة من البداية
            listening = false
            tasmeeMatched = tasmeeWords.count { it.ayah == 0 }
            return
        }
        startRecorder()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            tasmeeSpoken = "جوالك ما فيه خدمة التعرّف على الصوت. ثبّت تطبيق قوقل (Google) وفعّل الكتابة بالصوت"
        }
        listenTasmee()
    }

    // سورة من سور التسميع: نفتح صفحتها ونبدأ
    fun startTasmeeSegment(s: Surah, f: Int, t: Int, index: Int, keepLog: Boolean) {
        if (s != surah) {
            stopPlaying()
            surah = s
            ayat = loadLocalSurah(context, s.number)
            mushafLines = loadMushafLines(context, s.number)
        }
        fromText = f.toString(); toText = t.toString()
        startTasmee(f, t, keepLog, "سورة ${s.name} (${arabicDigits(index)} من ${arabicDigits(tasmeeTotal)}) · آية ${arabicDigits(f)} إلى ${arabicDigits(t)}")
    }

    // زر التسميع: سورة وحدة، أو عدة سور إذا اخترت «عدة سور» (نفس تحديد القراءة)
    fun startTasmeeAuto() {
        stopPlaying()
        if (!multiOn) { startTasmee(); return }
        val order = multiOrder(mFromSurah, mToSurah).map { s ->
            val (f, t) = multiRangeFor(s, mFromSurah, mFromAyah, mToSurah, mToAyah)
            Triple(s, f, t)
        }
        tasmeeTotal = order.size
        tasmeeQueue = order.drop(1)
        val (s, f, t) = order.first()
        startTasmeeSegment(s, f, t, 1, keepLog = false)
    }

    fun endTasmee() {
        tasmeeQueue = emptyList()
        stopRecorder()
        recognizer.cancel()
        wordPlayer.stop()
        speakingWord = false
        listening = false
        tasmeeOn = false
    }

    // إيقاف مؤقت: نوقف السماع ونحفظ مكانك
    fun pauseTasmee() {
        tasmeePaused = true
        stopRecorder() // نقفل ملف التسجيل عشان تقدر تسمعه
        recognizer.cancel()
        wordPlayer.stop()
        speakingWord = false
        listening = false
    }

    fun continueTasmee() {
        tasmeePaused = false
        player.stop()
        if (recHolder[0] == null && (recOk || recNote.isEmpty())) startRecorder()
        tasmeeStart = tasmeeErrorAt ?: tasmeeMatched
        tasmeeMatched = tasmeeStart
        tasmeeSpoken = ""
        tasmeeRetries = 0
        listenTasmee()
    }

    // تسمع صوتك في الآية، أو الشيخ الحصري المعلّم
    fun playMyAyah(a: Int) {
        if (!ayahClips.containsKey(a)) return
        if (!tasmeePaused) pauseTasmee() // يقفل التسجيل ويقسمه على الآيات
        val clip = ayahClips[a] ?: return
        val f = recFile(clip.first)
        if (!f.exists()) return
        val item = MediaItem.Builder()
            .setUri(android.net.Uri.fromFile(f))
            .setMediaId("tjyou")
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(clip.second)
                    .setEndPositionMs(clip.third)
                    .build()
            ).build()
        player.setMediaItem(item)
        player.repeatMode = Player.REPEAT_MODE_OFF
        player.prepare(); player.play()
        playingKey = ""
    }

    fun playSheikhAyah(a: Int) {
        if (!tasmeePaused) pauseTasmee()
        val url = if (a == 0) ayahUrl(reciters[3], 1, 1) else ayahUrl(reciters[3], surah.number, a)
        player.setMediaItem(MediaItem.Builder().setUri(url).setMediaId("tjsheikh").build())
        player.repeatMode = Player.REPEAT_MODE_OFF
        player.prepare(); player.play()
        playingKey = ""
    }

    // رجوع: لبداية الآية الحالية، وإذا كنت في أولها فللآية اللي قبلها
    fun backTasmee() {
        if (tasmeeWords.isEmpty()) return
        recognizer.cancel()
        wordPlayer.stop()
        speakingWord = false
        val pos = (tasmeeErrorAt ?: tasmeeMatched).coerceAtMost(tasmeeWords.size - 1)
        val ayah = tasmeeWords[pos].ayah
        val ayahStart = tasmeeWords.indexOfFirst { it.ayah == ayah }
        val target = if (pos > ayahStart) ayahStart
        else tasmeeWords.indexOfFirst { it.ayah == ayah - 1 }.takeIf { it >= 0 } ?: 0
        tasmeeMatched = target
        tasmeeStart = target
        tasmeeErrorAt = null
        tasmeeWrong = ""
        tasmeeSpoken = ""
        tasmeeRetries = 0
        listenTasmee()
    }

    fun onTasmeeSpeech(text: String, final: Boolean) {
        if (!tasmeeOn || speakingWord) return
        tasmeeSpoken = text
        tasmeeRetries = 0
        // بعد الغلط: تعيد من الكلمة اللي قبل أو من أول الآية، ونكمل معك بدون ما تضغط شي
        tasmeeErrorAt?.let { err ->
            val ayahStart = tasmeeWords.indexOfFirst { it.ayah == tasmeeWords[err].ayah }
            val prevAyah = tasmeeWords.getOrNull(ayahStart - 1)?.ayah
            val prevStart = if (prevAyah == null) ayahStart else tasmeeWords.indexOfFirst { it.ayah == prevAyah }
            val lo = maxOf(0, minOf(prevStart, err - 12))
            var best: TasmeeResult? = null
            var bestStart = err
            for (s0 in err downTo lo) {
                val rr = alignRecitation(tasmeeWords, s0, text, final)
                if (best == null || rr.matched > best.matched) { best = rr; bestStart = s0 }
            }
            if (best != null && best.matched > err) {
                tasmeeErrorAt = null
                tasmeeWrong = ""
                tasmeeStart = bestStart
            } else {
                // لسا ما وصلت للكلمة الصحيحة: نخلي الغلط ظاهر ونكمل نسمع
                if (final) { tasmeeStart = err; listenTasmee() }
                return
            }
        }
        var r = alignRecitation(tasmeeWords, tasmeeStart, text, final)
        // إذا بدأ بالآية الأولى مباشرة بدون البسملة، نقبلها ونكمل
        if (r.errorAt == 0 && tasmeeStart == 0 && tasmeeWords.firstOrNull()?.ayah == 0) {
            val skip = tasmeeWords.indexOfFirst { it.ayah != 0 }
            val r2 = alignRecitation(tasmeeWords, skip, text, final)
            if (r2.errorAt == null || r2.errorAt > skip) { tasmeeStart = skip; r = r2 }
        }
        // الجهاز رجع يسمع متأخر وما لحق أول كلمة، وأنت كمّلت صح بعدها: ما نحسبها غلط
        if (r.errorAt != null && r.cutStart && autoSession[0] && tasmeeErrorAt == null) {
            val r2 = alignRecitation(tasmeeWords, r.errorAt + 1, text, final)
            if (r2.errorAt == null || r2.errorAt > r.errorAt + 1) { tasmeeStart = r.errorAt + 1; r = r2 }
        }
        // إذا كان فيه غلط وقلت الكلمة الصحيحة، نشيل الغلط ونكمل
        tasmeeErrorAt?.let { if (r.matched > it) { tasmeeErrorAt = null; tasmeeWrong = "" } }
        // آية خلصت: نحفظ مكان صوتك فيها
        val before = tasmeeMatched
        tasmeeMatched = r.matched
        recHolder[0]?.let { rec ->
            val now = rec.positionMs
            tasmeeWords.withIndex()
                .filter { (i, w) -> i in before until r.matched && (i == tasmeeWords.size - 1 || tasmeeWords[i + 1].ayah != w.ayah) }
                .forEach { (_, w) ->
                    ayahClips[w.ayah] = Triple(recFileIndex, maxOf(0L, lastBoundaryMs - 300), now + 700)
                    ayahDone += w.ayah to now
                    lastBoundaryMs = now
                    playAyah = w.ayah
                }
        }
        when {
            r.errorAt != null -> {
                tasmeeErrorAt = r.errorAt
                tasmeeWrong = r.wrongWord ?: ""
                // نسجل الغلط مرة وحدة لكل كلمة
                if (tasmeeMistakes.lastOrNull()?.index != r.errorAt) {
                    val w = tasmeeWords[r.errorAt]
                    tasmeeMistakes += Mistake(r.errorAt, w.ayah, w.display, tasmeeWrong, if (tasmeeTotal > 1) surah.name else "")
                    MistakeLog.add(context, SavedMistake(surah.number, w.ayah, w.display, tasmeeWrong, System.currentTimeMillis()))
                }
                // غلط: نوضح الصح ونرجع نسمع على طول؛ تعيد من قبلها وتكمل بدون ما تضغط تشغيل
                recognizer.cancel()
                listening = false
                tasmeeStart = r.errorAt
                scope.launch {
                    delay(300)
                    if (tasmeeOn && !tasmeePaused && tasmeeErrorAt != null) listenTasmee()
                }
            }
            r.matched >= tasmeeWords.size -> {
                recognizer.cancel()
                listening = false
                // خلصت السورة كاملة: تنحسب مراجعة، وإذا ما كانت في حفظك تنضاف «حافظها»
                if (from == 1 && to == surah.ayahCount) {
                    if (Hifz.status(context, surah.number) == 0) Hifz.setStatus(context, surah.number, 2)
                    else Hifz.markReviewed(context, surah.number)
                }
                // خلصت السورة: ننتقل للسورة الجاية
                tasmeeQueue.firstOrNull()?.let { (ns, nf, nt) ->
                    val idx = tasmeeTotal - tasmeeQueue.size + 1
                    tasmeeQueue = tasmeeQueue.drop(1)
                    scope.launch {
                        delay(900)
                        if (tasmeeOn) startTasmeeSegment(ns, nf, nt, idx, keepLog = true)
                    }
                }
            }
            final -> {
                tasmeeStart = r.matched
                listenTasmee(preroll = true)
            }
        }
    }

    // ===== الأوامر الصوتية =====
    // جملة وحدة ممكن فيها أكثر من أمر، ننفذها كلها مع بعض
    fun applyCommand(c: VoiceCommand) {
        // عدة سور: نحوّل للتبويب ونبدأ القراءة على طول
        if (c.isMulti) {
            c.reciterIndex?.let { if (reciters[it] != reciter) { stopPlaying(); reciter = reciters[it] } }
            if (c.nextReciter) { stopPlaying(); reciter = reciters[(reciters.indexOf(reciter) + 1) % reciters.size] }
            c.loop?.let { loop = it }
            tasmeeOn = false
            multiOn = true
            mFromSurah = c.multiFrom!!
            mFromAyah = (c.multiFromAyah ?: 1).toString()
            mToSurah = c.multiTo!!
            mToAyah = (c.multiToAyah ?: c.multiTo.ayahCount).toString()
            if (!c.pause) startMulti()
            return
        }
        val newSurah = c.surah ?: surah
        val surahChanged = newSurah != surah
        var newReciter = reciter
        c.reciterIndex?.let { newReciter = reciters[it] }
        if (c.nextReciter) newReciter = reciters[(reciters.indexOf(reciter) + 1) % reciters.size]
        val reciterChanged = newReciter != reciter

        // المقطع: اللي قاله، أو السورة كاملة إذا غيّر السورة بدون ما يحدد
        var f = from
        var t = to
        when {
            c.hasRange -> { f = c.from ?: 1; t = c.to ?: f }
            surahChanged -> { f = 1; t = newSurah.ayahCount }
        }
        if (c.addAyah && t < newSurah.ayahCount) t++
        val rangeChanged = f != from || t != to

        val newLoop = c.loop ?: loop

        if (surahChanged || reciterChanged) stopPlaying()
        if (surahChanged) {
            tasmeeOn = false
            surah = newSurah
        }
        reciter = newReciter
        fromText = f.toString()
        toText = t.toString()
        loop = newLoop
        player.repeatMode = if (newLoop) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        c.tajweed?.let { tajweed = it }
        if (c.zoom > 0) fontSize = (fontSize + 6f).coerceAtMost(72f)
        if (c.zoom < 0) fontSize = (fontSize - 6f).coerceAtLeast(14f)

        when {
            c.tasmee -> {
                if (!surahChanged) startTasmee(f, t)
                else lastHeard = "اختار السورة أول، بعدين قل تسميع"
            }
            c.pause -> player.pause()
            // تشغيل إذا طلب، أو إذا غيّر السورة أو القارئ أو المقطع، أو طلب التكرار
            c.play || surahChanged || reciterChanged || (rangeChanged && !c.addAyah) || c.loop == true ->
                startPlaying(newReciter, newSurah, f, t, newLoop)
            c.addAyah && playingKey.isNotEmpty() -> {
                // نضيف الآية للتشغيل الحالي بدون ما نوقفه
                player.addMediaItem(ayahItem(t, newReciter, newSurah))
                playingKey = "${newReciter.name}|${newSurah.number}|$f|$t"
            }
        }
    }

    fun handleCommand(raw: String): Boolean {
        val c = parseVoiceCommand(raw, surah)
        if (!c.understood) return false
        lastHeard = "فهمت: " + describeCommand(c)
        applyCommand(c)
        return true
    }

    fun onCommandResults(options: List<String>) {
        if (voiceSearch) {
            voiceSearch = false
            val hit = options.firstNotNullOfOrNull { findAyahByVoice(context, it) }
            if (hit == null) { lastHeard = "ما لقيت الآية، اقرأ جزء أطول منها: ${options.firstOrNull() ?: ""}"; return }
            if (hit.surah != surah) changeSurah(hit.surah)
            fromText = hit.ayah.toString(); toText = hit.ayah.toString()
            lastHeard = "لقيتها: سورة ${hit.surah.name} · آية ${arabicDigits(hit.ayah)}"
            return
        }
        // نجرب كل الاحتمالات اللي سمعها الجوال، ونأخذ أول وحدة مفهومة
        if (options.none { handleCommand(it) }) {
            lastHeard = "ما فهمت: ${options.firstOrNull() ?: ""}"
        }
    }

    // نربط مستمع الصوت بآخر نسخة من الدوال
    val onFinal by rememberUpdatedState<(List<String>) -> Unit> { options ->
        if (tasmeeOn) {
            // الجهاز يعطينا كذا احتمال لكلامك: ناخذ اللي يطابق القرآن أكثر
            val best = options.maxByOrNull { o ->
                val r = alignRecitation(tasmeeWords, tasmeeStart, o, true)
                r.matched * 2 + if (r.errorAt == null) 1 else 0
            } ?: options.first()
            onTasmeeSpeech(best, true)
        } else onCommandResults(options)
    }
    val onPartial by rememberUpdatedState<(String) -> Unit> { text ->
        if (tasmeeOn) onTasmeeSpeech(text, false)
    }
    val onSpeechError by rememberUpdatedState<(Int) -> Unit> { code ->
        if (tasmeeOn && recOk && (code == SpeechRecognizer.ERROR_AUDIO || code == SpeechRecognizer.ERROR_CLIENT ||
                code == SpeechRecognizer.ERROR_SERVER || code == 13 /* لغة/مصدر غير مدعوم */) && tasmeeMatched == 0
        ) {
            // خدمة التعرّف في جوالك ما تقبل صوت التسجيل: نكمل التسميع بدون تسجيل
            stopRecorder()
            recOk = false
            recNote = "جوالك ما يسمح بالتسجيل مع التسميع، فكمّلنا بدون تسجيل"
            listenTasmee()
        } else if (tasmeeOn && speakingWord) {
            // الجوال يتكلم الحين، ما نسوي شي
        } else if (tasmeeOn && tasmeeMatched < tasmeeWords.size) {
            // في التسميع: إذا سكت شوي نرجع نسمع تلقائيًا
            if ((code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                    code == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || code == SpeechRecognizer.ERROR_CLIENT) &&
                tasmeeRetries < 8 && !tasmeePaused
            ) {
                tasmeeRetries++
                tasmeeStart = tasmeeErrorAt ?: tasmeeMatched
                listenTasmee(preroll = tasmeeErrorAt == null)
            } else {
                tasmeeSpoken = "توقف الاستماع، اضغط متابعة"
            }
        } else if (!tasmeeOn) {
            lastHeard = "ما سمعتك، اضغط الميكروفون وحاول مرة ثانية"
        }
    }

    DisposableEffect(recognizer) {
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { listening = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { listening = false; recHolder[0]?.markGap() }
            override fun onError(error: Int) {
                listening = false
                recHolder[0]?.markGap()
                onSpeechError(error)
            }
            override fun onResults(results: Bundle?) {
                listening = false
                recHolder[0]?.markGap()
                val options = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!options.isNullOrEmpty()) onFinal(options)
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                if (!text.isNullOrBlank()) onPartial(text)
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        onDispose { recognizer.destroy() }
    }

    fun startListening() {
        if (player.isPlaying) player.volume = 0.2f
        recognizer.startListening(listenIntent(partial = false))
    }

    LaunchedEffect(listening) { if (!listening) player.volume = 1f }

    var pendingTasmee by remember { mutableStateOf(false) }
    // التسميع بالتجويد معرّف تحت، فنحفظ له مرجع هنا
    val startTjRef = remember { mutableStateOf<() -> Unit>({}) }
    val micPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) lastHeard = "لازم تسمح للتطبيق باستخدام الميكروفون"
        else if (pendingTasmee) { if (tajweed) startTjRef.value() else startTasmeeAuto() }
        else startListening()
        pendingTasmee = false
    }

    fun hasMic() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

    fun onMicClick() {
        if (hasMic()) startListening() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    // زر الرجوع في الجوال: من صفحة التسميع يرجع للقائمة الرئيسية
    BackHandler(enabled = tasmeeOn) { endTasmee() }

    // ===== التسميع بالتجويد =====
    val recorderHolder = remember { arrayOfNulls<android.media.MediaRecorder>(1) }
    fun tjFile(a: Int) = File(File(context.cacheDir, "tajweed").apply { mkdirs() }, "ayah_${surah.number}_$a.m4a")

    fun tjStopRecording() {
        val r = recorderHolder[0] ?: return
        try { r.stop() } catch (e: Exception) { }
        r.release()
        recorderHolder[0] = null
        tjRecording = false
    }

    // يشغّل صوتك ثم صوت الحصري المعلّم لنفس الآية
    fun tjPlay(you: Boolean, sheikh: Boolean) {
        val items = mutableListOf<MediaItem>()
        val f = tjFile(tjAyah)
        if (you && f.exists()) items += MediaItem.Builder().setUri(android.net.Uri.fromFile(f)).setMediaId("tjyou").build()
        if (sheikh) {
            val url = if (tjAyah == 0) ayahUrl(reciters[3], 1, 1) else ayahUrl(reciters[3], surah.number, tjAyah)
            items += MediaItem.Builder().setUri(url).setMediaId("tjsheikh").build()
        }
        if (items.isEmpty()) return
        player.setMediaItems(items)
        player.repeatMode = Player.REPEAT_MODE_OFF
        player.prepare()
        player.play()
        playingKey = ""
    }

    fun tjStartRecording() {
        player.stop()
        val f = tjFile(tjAyah)
        try {
            @Suppress("DEPRECATION")
            val r = if (android.os.Build.VERSION.SDK_INT >= 31) android.media.MediaRecorder(context) else android.media.MediaRecorder()
            r.setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(44100)
            r.setAudioEncodingBitRate(128000)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            recorderHolder[0] = r
            tjRecording = true
            tjHasRec = false
        } catch (e: Exception) {
            lastHeard = "تعذر التسجيل، تأكد من إذن الميكروفون"
            tjRecording = false
        }
    }

    fun tjFinishRecording() {
        tjStopRecording()
        tjHasRec = tjFile(tjAyah).exists()
        tjPlay(you = true, sheikh = true) // صوتك وبعده الشيخ تلقائيًا
    }

    fun tjGo(a: Int) {
        tjStopRecording()
        player.stop()
        tjAyah = a
        tjHasRec = tjFile(a).exists()
    }

    fun startTajweedPractice() {
        stopPlaying()
        tasmeeOn = false
        tjOn = true
        tjGo(if (from == 1) 0 else from)
    }

    startTjRef.value = { startTajweedPractice() }

    fun endTajweedPractice() {
        tjStopRecording()
        player.stop()
        tjOn = false
    }

    DisposableEffect(Unit) { onDispose { tjStopRecording(); stopRecorder() } }
    BackHandler(enabled = tjOn) { endTajweedPractice() }

    if (showSettings) {
        SettingsDialog(
            reciter = reciter,
            onReciter = { if (it != reciter) { stopPlaying(); reciter = it } },
            fontSize = fontSize,
            onFontSize = { fontSize = it.coerceIn(16f, 60f) },
            startLast = startLast, onStartLast = { startLast = it },
            loop = loop, onLoop = { loop = it; player.repeatMode = if (it) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF },
            announce = announce, onAnnounce = { announce = it },
            sleepLeftMin = if (sleepEnd > 0) ((sleepEnd - System.currentTimeMillis()) / 60000 + 1).toInt() else 0,
            onSleep = { min -> sleepEnd = if (min <= 0) 0L else System.currentTimeMillis() + min * 60_000L },
            speed = speed, onSpeed = { speed = it },
            ayahRepeat = ayahRepeat, onAyahRepeat = { ayahRepeat = it; stopPlaying() },
            themeMode = themeMode, onTheme = { themeMode = it },
            remind = remind, remindH = remindH,
            onRemind = { on, h ->
                remind = on; remindH = h
                if (on) Reminder.schedule(context, h, 0) else Reminder.cancel(context)
            },
            onFeature = { featureDialog = it; showSettings = false },
            onVoiceSearch = { showSettings = false; voiceSearch = true; onMicClick() },
            dueCount = Hifz.dueToday(context).size,
            onClose = { showSettings = false }
        )
    }
    when (featureDialog) {
        "hifz" -> HifzMapDialog { featureDialog = "" }
        "review" -> ReviewDialog(
            onClose = { featureDialog = "" },
            onTasmee = { s -> featureDialog = ""; endTasmee(); multiOn = false; changeSurah(s); fromText = "1"; toText = s.ayahCount.toString()
                scope.launch { delay(400); if (hasMic()) startTasmee(1, s.ayahCount) else { pendingTasmee = true; micPermission.launch(Manifest.permission.RECORD_AUDIO) } } },
            onListen = { s -> featureDialog = ""; endTasmee(); multiOn = false; changeSurah(s)
                scope.launch { delay(400); startPlaying(s = s, f = 1, t = s.ayahCount) } }
        )
        "mistakes" -> MistakesDialog(onClose = { featureDialog = "" }) { s, a ->
            featureDialog = ""; endTasmee(); changeSurah(s); if (a > 0) { fromText = a.toString(); toText = a.toString() }
        }
    }

    fun onTasmeeClick() {
        if (tjOn) { endTajweedPractice(); return }
        if (tasmeeOn) { endTasmee(); return }
        // التجويد شغّال + تسميع = التسميع بالتجويد (تسجيل ومقارنة)
        if (tajweed) {
            if (hasMic()) startTajweedPractice() else {
                pendingTasmee = true
                micPermission.launch(Manifest.permission.RECORD_AUDIO)
            }
            return
        }
        if (hasMic()) startTasmeeAuto() else {
            pendingTasmee = true
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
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
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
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
                                changeSurah(s)
                            }
                        )
                    }
                }
            }
            Button(
                onClick = { showSettings = true },
                colors = ButtonDefaults.buttonColors(containerColor = PaperSoftBtn, contentColor = Ink),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) { Text("⚙ الإعدادات", fontWeight = FontWeight.Bold) }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { shareApp(context) },
                colors = ButtonDefaults.buttonColors(containerColor = Yellow, contentColor = InkDark),
                shape = RoundedCornerShape(12.dp)
            ) { Text("مشاركة", fontWeight = FontWeight.Bold) }
        }

        // صندوق الآيات
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Paper)
                .border(1.dp, Color(0xFFE8DDBE), RoundedCornerShape(20.dp))
        ) {
            // أدوات: تكبير، تصغير، تجويد، تسميع
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ZoomButton("+", Yellow) { fontSize = (fontSize + 4f).coerceAtMost(72f) }
                ZoomButton("−", PaperSoftBtn) { fontSize = (fontSize - 4f).coerceAtLeast(14f) }
                Text("${arabicDigits((fontSize / 26f * 100).toInt())}٪", color = Muted, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                ToggleChip("تجويد", tajweed) { tajweed = !tajweed }
                ToggleChip(if (hideOnly && tasmeeOn) "إظهار" else "إخفاء", hideOnly && tasmeeOn) {
                    if (hideOnly && tasmeeOn) endTasmee() else { endTasmee(); stopPlaying(); startTasmee(listen = false) }
                }
                ToggleChip(
                    if ((tasmeeOn && !hideOnly) || tjOn) "إنهاء التسميع" else if (tajweed) "تسميع بالتجويد" else "تسميع",
                    (tasmeeOn && !hideOnly) || tjOn
                ) { if (hideOnly && tasmeeOn) { endTasmee(); onTasmeeClick() } else onTasmeeClick() }
            }
            if (tajweed && !tasmeeOn && tajSegs == null) {
                Text(
                    if (tajError) "التجويد يحتاج إنترنت، اضغط هنا للمحاولة" else "جاري تحميل ألوان التجويد…",
                    color = Muted, fontSize = 12.sp,
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 2.dp)
                        .clickable { reloadKey++ }
                )
            }
            if (tajweed && !tasmeeOn) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    tajweedLegend.forEach { k ->
                        val r = tajweedRules.getValue(k)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(r.color))
                            Spacer(Modifier.width(4.dp))
                            Text(r.name, fontSize = 12.sp, color = Muted)
                        }
                    }
                }
            }
            HorizontalDivider(color = Color(0xFFEFE6CC))

            // ===== النزول التلقائي للآية =====
            val scrollState = rememberScrollState()
            val density = LocalDensity.current
            // صفحات المصحف تُستخدم دائمًا، إلا لما يكون التجويد شغّال (يحتاج النص الملوّن)
            val useMushaf = mushafLines.isNotEmpty() && (!tajweed || tasmeeOn)
            val ayahYs = remember(surah) { HashMap<Int, Float>() }
            var mushafY by remember { mutableFloatStateOf(0f) }
            // ١٠٠٪ = خط أكبر من سطر المصحف بربع، والكلمات تترتب في أسطر أقصر
            // ٨٠٪ = أسطر المصحف نفسها بالضبط
            val zoom = (fontSize / 26f).coerceIn(0.5f, 2.6f) * 1.25f

            // التسميع على صفحة المصحف: الكلمات المخفية تبقى مكانها بدون ما تبان
            val shownCount = tasmeeErrorAt?.let { it + 1 } ?: tasmeeMatched
            val revealed = remember(tasmeeWords, shownCount, tasmeeErrorAt) {
                tasmeeWords.take(shownCount).filterIndexed { i, _ -> i != tasmeeErrorAt }
                    .map { "${it.ayah}:${it.word}" }.toSet()
            }
            val errorKey = tasmeeErrorAt?.let { tasmeeWords.getOrNull(it) }?.let { "${it.ayah}:${it.word}" }
            val tasmeeAyahs = remember(tasmeeWords) { tasmeeWords.map { it.ayah }.filter { it > 0 }.toSet() }
            val doneAyahs = remember(tasmeeWords, tasmeeMatched) {
                tasmeeAyahs.filter { a -> tasmeeWords.withIndex().filter { it.value.ayah == a }.all { it.index < tasmeeMatched } }.toSet()
            }
            val basmalaCount = tasmeeWords.count { it.ayah == 0 }
            val endColor = Color(0xFF7A5C1E)

            fun wordLook(w: MWord): WordLook {
                val a = w.ayah
                if (tasmeeOn && a in tasmeeAyahs) {
                    val c = when (w.type) {
                        'w' -> when ("$a:${w.pos}") {
                            errorKey -> Wrong
                            in revealed -> Correct
                            else -> Color.Transparent
                        }
                        'e' -> if (a in doneAyahs) endColor else Color.Transparent
                        else -> Faded
                    }
                    return WordLook(c, Color.Transparent)
                }
                // في التسميع: الآيات اللي برا المقطع ما تبان
                if (tasmeeOn) return WordLook(Color.Transparent, Color.Transparent)
                val inRange = tasmeeOn.not() && (whole || a in from..to)
                val c = when {
                    !inRange -> Faded
                    w.type == 'e' -> endColor
                    else -> Ink
                }
                val bg = if (!tasmeeOn && a == currentAyah) Highlight else Color.Transparent
                return WordLook(c, bg)
            }
            val basmalaLook = when {
                tasmeeOn && basmalaCount > 0 ->
                    WordLook(if (tasmeeMatched >= basmalaCount) Correct else Color.Transparent, Color.Transparent)
                else -> WordLook(Ink, if (currentAyah == 0 && !tasmeeOn) Highlight else Color.Transparent)
            }

            // في التسميع: نعرض الأسطر لين السطر اللي فيه الكلمة الجاية بس، فالنص ينكتب وأنت تقرأ
            val shownLines = remember(mushafLines, tasmeeOn, tasmeeWords, tasmeeMatched, tasmeeErrorAt) {
                if (!tasmeeOn || tasmeeWords.isEmpty()) mushafLines else {
                    val done = tasmeeErrorAt == null && tasmeeMatched >= tasmeeWords.size
                    val at = tasmeeWords[minOf(tasmeeErrorAt ?: tasmeeMatched, tasmeeWords.size - 1)]
                    val lastAyah = tasmeeWords.last().ayah
                    val end = when {
                        done -> mushafLines.indexOfLast { l -> l.words.any { it.type == 'w' && it.ayah == lastAyah } }
                        at.ayah == 0 -> mushafLines.indexOfFirst { it.isBasmala }
                        else -> mushafLines.indexOfFirst { l -> l.words.any { it.type == 'w' && it.ayah == at.ayah && it.pos == at.word } }
                    }.let { if (it < 0) mushafLines.size - 1 else it }
                    mushafLines.filterIndexed { i, l ->
                        i <= end && (l.isHeader || (l.isBasmala && basmalaCount > 0 && tasmeeMatched >= basmalaCount) ||
                            l.words.any { it.type == 'w' && it.ayah in tasmeeAyahs })
                    }
                }
            }

            val mushafTarget = when {
                tasmeeOn -> tasmeeWords.getOrNull(minOf(tasmeeMatched, tasmeeWords.size - 1))?.ayah ?: 0
                currentAyah >= 0 -> currentAyah
                else -> from
            }
            LaunchedEffect(mushafTarget, useMushaf, mushafLines, zoom) {
                if (!useMushaf) return@LaunchedEffect
                kotlinx.coroutines.delay(80) // ننتظر الرسم يخلص
                if (mushafTarget <= 1) { scrollState.animateScrollTo(0); return@LaunchedEffect }
                val ly = ayahYs[mushafTarget] ?: return@LaunchedEffect
                val pad = with(density) { 12.dp.toPx() }
                val margin = with(density) { 70.dp.toPx() }
                val y = pad + mushafY + ly - margin
                scrollState.animateScrollTo(y.toInt().coerceIn(0, scrollState.maxValue))
            }
            var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
            var textY by remember { mutableFloatStateOf(0f) }
            val body = if (tasmeeOn) {
                tasmeeText(tasmeeWords, tasmeeMatched, tasmeeErrorAt)
            } else {
                if (tjOn) ayatText(ayat.filter { it.number == tjAyah }, 1, 999, true, -1, tajSegs)
                else ayatText(ayat, from, to, whole, currentAyah, if (tajweed) tajSegs else null)
            }
            // الهدف: الآية اللي تنقرأ، وإذا ما فيه قراءة فأول آية في المقطع
            val target = when {
                tasmeeOn -> -2
                currentAyah >= 0 -> currentAyah
                else -> from
            }
            LaunchedEffect(target, textLayout) {
                if (useMushaf) return@LaunchedEffect
                val layout = textLayout ?: return@LaunchedEffect
                val pad = with(density) { 12.dp.toPx() }
                val margin = with(density) { 70.dp.toPx() }
                val y = when (target) {
                    -2 -> scrollState.maxValue.toFloat()
                    0 -> 0f
                    else -> {
                        val ann = body.getStringAnnotations("ayah", 0, body.length)
                            .firstOrNull { it.item == target.toString() } ?: return@LaunchedEffect
                        val line = layout.getLineForOffset(ann.start.coerceAtMost(layout.layoutInput.text.length - 1))
                        pad + textY + layout.getLineTop(line) - margin
                    }
                }
                scrollState.animateScrollTo(y.toInt().coerceIn(0, scrollState.maxValue))
            }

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
                    .verticalScroll(scrollState)
                    .padding(horizontal = 6.dp, vertical = 12.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                when {
                    ayat.isEmpty() -> CircularProgressIndicator(color = Yellow, modifier = Modifier.padding(40.dp))
                    useMushaf -> Box(Modifier.onGloballyPositioned { mushafY = it.positionInParent().y }) {
                        MushafSurah(
                            lines = shownLines,
                            sizeLines = mushafLines,
                            scale = zoom,
                            look = { wordLook(it) },
                            basmalaLook = basmalaLook,
                            ayahYs = ayahYs
                        )
                        // في بداية التسميع: نوضح وش يصير، بدل صفحة فاضية كأن فيه خطأ
                        if (tasmeeOn && tasmeeMatched == 0 && tasmeeErrorAt == null) {
                            Column(
                                Modifier.fillMaxWidth().padding(top = 150.dp, start = 24.dp, end = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(if (hideOnly) "🙈" else "🎤", fontSize = 40.sp)
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    if (hideOnly) "الآيات مخفية، اقرأ من حفظك\nولما تحتاج اضغط «اكشف كلمة» أو «اكشف آية» تحت"
                                    else "ابدأ القراءة من حفظك" +
                                        (if (basmalaCount > 0) "، من البسملة" else "") +
                                        "\nوكل كلمة تقولها صح تنكتب هنا في مكانها",
                                    color = Muted, fontSize = 17.sp, textAlign = TextAlign.Center,
                                    lineHeight = 28.sp
                                )
                            }
                        }
                    }
                    else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        SurahHeader(surah.name)
                        Spacer(Modifier.height(10.dp))
                        // في التسميع البسملة تنكتب لما تقولها، فما نعرضها هنا
                        if (!tasmeeOn) Text(
                            BASMALA,
                            fontFamily = QuranFont,
                            fontSize = (fontSize * 1.05f).sp,
                            lineHeight = (fontSize * 2f).sp,
                            color = Ink,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (currentAyah == 0) Highlight else Color.Transparent)
                                .padding(horizontal = 8.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            body,
                            // نص التجويد مكتوب بطريقة مختلفة عن خط المصحف، فنستخدم له خط أميري
                            // عشان الحركات تجلس فوق حروفها بالضبط في أي حجم
                            fontFamily = if (tajweed && tajSegs != null) TajweedFont else QuranFont,
                            fontSize = fontSize.sp,
                            lineHeight = (fontSize * 2.1f).sp,
                            textAlign = TextAlign.Center,
                            onTextLayout = { textLayout = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { textY = it.positionInParent().y }
                        )
                    }
                }
            }
        }

        // شريط التشغيل: تتحكم في القراءة (السابق / تشغيل / التالي / تقديم)
        if (playingKey.isNotEmpty() && !tasmeeOn && !tjOn) {
            LaunchedEffect(playingKey) {
                while (true) {
                    posMs = player.currentPosition.coerceAtLeast(0L)
                    durMs = player.duration.let { if (it == androidx.media3.common.C.TIME_UNSET) 0L else it }
                    nowTitle = player.mediaMetadata.title?.toString() ?: ""
                    itemIndex = player.currentMediaItemIndex
                    itemCount = player.mediaItemCount
                    delay(400)
                }
            }
            MiniPlayer(
                title = nowTitle.ifEmpty { "سورة ${surah.name}" },
                reciter = reciter.name,
                playing = isPlaying,
                posMs = posMs, durMs = durMs,
                index = itemIndex, count = itemCount,
                sleepLeftMin = if (sleepEnd > 0) ((sleepEnd - System.currentTimeMillis()) / 60000 + 1).toInt() else 0,
                onPrev = { if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem() else player.seekTo(0) },
                onPlayPause = { if (player.isPlaying) player.pause() else player.play() },
                onNext = { if (player.hasNextMediaItem()) player.seekToNextMediaItem() },
                onSeek = { player.seekTo(it); posMs = it },
                onStop = { stopPlaying() }
            )
        }

        // لوحة التحكم: ما تاخذ أكثر من نص الشاشة، وتقدر تصغّرها
        val maxPanel = (LocalConfiguration.current.screenHeightDp * 0.5f).dp
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Panel)
                .heightIn(max = maxPanel)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (tjOn) {
                TajweedPracticePanel(
                    ayah = tjAyah,
                    from = from, to = to,
                    recording = tjRecording,
                    hasRec = tjHasRec,
                    nowPlaying = if (isPlaying) nowPlayingId else "",
                    onRecord = { if (tjRecording) tjFinishRecording() else tjStartRecording() },
                    onYou = { tjPlay(you = true, sheikh = false) },
                    onSheikh = { tjPlay(you = false, sheikh = true) },
                    onBoth = { tjPlay(you = true, sheikh = true) },
                    onPrev = { tjGo(if (tjAyah <= 1 && from == 1) 0 else maxOf(if (from == 1) 0 else from, tjAyah - 1)) },
                    onNext = { if (tjAyah < to) tjGo(tjAyah + 1) },
                    onEnd = { endTajweedPractice() }
                )
            } else if (!tasmeeOn) {
                Text(
                    if (panelOpen) "▾ تصغير الأزرار" else "▴ إظهار كل الأزرار",
                    color = PanelMuted, fontSize = 13.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { panelOpen = !panelOpen }
                        .padding(vertical = 2.dp),
                    textAlign = TextAlign.Center
                )
            }
            if (tjOn) {
                // اللوحة فوق
            } else if (tasmeeOn && hideOnly) {
                HidePanel(
                    shown = tasmeeMatched, total = tasmeeWords.size,
                    onWord = { tasmeeMatched = (tasmeeMatched + 1).coerceAtMost(tasmeeWords.size) },
                    onAyah = {
                        val cur = tasmeeWords.getOrNull(tasmeeMatched)?.ayah
                        var i = tasmeeMatched
                        while (i < tasmeeWords.size && tasmeeWords[i].ayah == cur) i++
                        tasmeeMatched = i
                    },
                    onBack = { tasmeeMatched = (tasmeeMatched - 1).coerceAtLeast(0) },
                    onAll = { tasmeeMatched = tasmeeWords.size },
                    onHideAll = { tasmeeMatched = 0 },
                    onEnd = { endTasmee() }
                )
            } else if (tasmeeOn) {
                TasmeePanel(
                    words = tasmeeWords,
                    matched = tasmeeMatched,
                    errorAt = tasmeeErrorAt,
                    wrong = tasmeeWrong,
                    spoken = tasmeeSpoken,
                    listening = listening,
                    from = from, to = to,
                    title = tasmeeTitle,
                    speaking = speakingWord,
                    paused = tasmeePaused,
                    mistakes = tasmeeMistakes,
                    playAyah = playAyah,
                    hasMyVoice = ayahClips.containsKey(playAyah),
                    recNote = recNote,
                    nowPlaying = if (isPlaying) nowPlayingId else "",
                    onPrevAyah = {
                        val opts = listOfNotNull(if (from == 1) 0 else null) + (from..to).toList()
                        val i = opts.indexOf(playAyah)
                        playAyah = opts.getOrElse(if (i <= 0) 0 else i - 1) { opts.first() }
                    },
                    onNextAyah = {
                        val opts = listOfNotNull(if (from == 1) 0 else null) + (from..to).toList()
                        val i = opts.indexOf(playAyah)
                        playAyah = opts.getOrElse(i + 1) { opts.last() }
                    },
                    onMyVoice = { playMyAyah(playAyah) },
                    onSheikh = { playSheikhAyah(if (playAyah < 0) (if (from == 1) 0 else from) else playAyah) },
                    onPause = { pauseTasmee() },
                    onContinue = { continueTasmee() },
                    onBack = { backTasmee() },
                    onRestart = { if (tasmeeTotal > 1) startTasmeeAuto() else startTasmee() },
                    onEnd = { endTasmee() }
                )
            } else {
                if (panelOpen) {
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
                                    .clickable {
                                        if (r != reciter) {
                                            stopPlaying()
                                            reciter = r
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(r.name, color = if (selected) InkDark else PanelText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                    }

                    // سورة وحدة أو عدة سور
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ModeTab("سورة وحدة", !multiOn, Modifier.weight(1f)) { if (multiOn) { stopPlaying(); multiOn = false } }
                        ModeTab("عدة سور", multiOn, Modifier.weight(1f)) { if (!multiOn) { stopPlaying(); multiOn = true } }
                    }
                    if (multiOn) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                            SurahPicker("من سورة", mFromSurah, Modifier.weight(1.4f)) { mFromSurah = it; mFromAyah = "1" }
                            AyahField("آية", mFromAyah, !whole, Modifier.weight(1f)) { mFromAyah = it }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                            SurahPicker("إلى سورة", mToSurah, Modifier.weight(1.4f)) { mToSurah = it; mToAyah = it.ayahCount.toString() }
                            AyahField("آية", mToAyah, !whole, Modifier.weight(1f)) { mToAyah = it }
                        }
                        // ملخص التحديد، وتحته زر الجزء كامل
                        Text(
                            if (mFromSurah == mToSurah) "سورة ${mFromSurah.name}"
                            else "من سورة ${mFromSurah.name} إلى سورة ${mToSurah.name}",
                            color = Yellow, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ModeTab("الجزء كامل", false, Modifier.weight(1f)) {
                                mFromSurah = juzAmma.first(); mFromAyah = "1"
                                mToSurah = juzAmma.last(); mToAyah = juzAmma.last().ayahCount.toString()
                            }
                            ModeTab("⇅ عكس الترتيب", false, Modifier.weight(1f)) {
                                val fs = mFromSurah; val fa = mFromAyah
                                mFromSurah = mToSurah; mFromAyah = "1"
                                mToSurah = fs; mToAyah = fs.ayahCount.toString()
                                if (fa != "1") mToAyah = fs.ayahCount.toString()
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(
                                checked = announce, onCheckedChange = { announce = it },
                                colors = SwitchDefaults.colors(checkedTrackColor = Yellow, checkedThumbColor = InkDark)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("يقول اسم السورة قبل ما يبدأها", color = PanelText, fontSize = 14.sp)
                        }
                        // كل سورة ومن أي آية لأي آية
                        Column(
                            Modifier.fillMaxWidth().heightIn(max = 170.dp).clip(RoundedCornerShape(12.dp)).background(PanelSoft)
                                .verticalScroll(rememberScrollState()).padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            multiOrder(mFromSurah, mToSurah).forEach { ms ->
                                val (f, t) = multiRangeFor(ms, mFromSurah, mFromAyah, mToSurah, mToAyah)
                                Row(Modifier.fillMaxWidth()) {
                                    Text("سورة ${ms.name}", color = PanelText, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    Text("من آية ${arabicDigits(f)} إلى ${arabicDigits(t)}", color = if (f == 1 && t == ms.ayahCount) PanelMuted else Yellow, fontSize = 14.sp)
                                }
                            }
                        }
                        Text(
                            if (preparing) "جاري التجهيز…"
                            else "${mFromSurah.name} ${arabicDigits(mFromAyah.toIntOrNull() ?: 1)} ← ${mToSurah.name} ${arabicDigits(mToAyah.toIntOrNull() ?: 1)} · ${arabicDigits(multiOrder(mFromSurah, mToSurah).size)} سور",
                            color = PanelMuted, fontSize = 13.sp
                        )
                    } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AyahField("من آية", fromText, !whole, Modifier.weight(1f)) { fromText = it }
                        AyahField("إلى آية", toText, !whole, Modifier.weight(1f)) { toText = it }
                    }
                    if (whole) {
                        Text("هذا القارئ يقرأ السورة كاملة، والتكرار يعيد السورة كلها", color = PanelMuted, fontSize = 13.sp)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                loop = !loop
                                player.repeatMode = if (loop) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
                            },
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(2.dp, Yellow),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (loop) Yellow else Color.Transparent,
                                contentColor = if (loop) InkDark else Yellow
                            )
                        ) { Text(if (loop) "التكرار شغّال" else "تكرار", fontWeight = FontWeight.ExtraBold) }

                        Button(
                            onClick = { addNextAyah() },
                            enabled = !whole && !multiOn,
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PanelSoft, contentColor = PanelText)
                        ) { Text("+ زِد آية", fontWeight = FontWeight.Bold) }
                    }
                }

                if (lastHeard.isNotEmpty()) {
                    Text(lastHeard, color = PanelMuted, fontSize = 13.sp)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(if (listening) Yellow else PanelSoft)
                            .clickable { onMicClick() },
                        contentAlignment = Alignment.Center
                    ) { Text("🎤", fontSize = 22.sp) }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        when {
                            playError -> "تعذر التشغيل، تأكد من الإنترنت"
                            multiOn && loop -> "يكرر السور حتى توقفه"
                            multiOn -> "يقرأ السور مرة واحدة"
                            whole && loop -> "يكرر السورة كاملة حتى توقفه"
                            whole -> "يقرأ السورة كاملة مرة واحدة"
                            loop -> "يكرر ${arabicDigits(from)}–${arabicDigits(to)} حتى توقفه"
                            else -> "يقرأ ${arabicDigits(from)}–${arabicDigits(to)} مرة واحدة"
                        },
                        color = PanelMuted, fontSize = 13.sp, modifier = Modifier.weight(1f)
                    )
                    CircleAction("■", "إيقاف", big = false) { stopPlaying() }
                    Spacer(Modifier.width(10.dp))
                    CircleAction(
                        if (isPlaying) "❚❚" else "▶",
                        if (isPlaying) "إيقاف مؤقت" else "تشغيل",
                        big = true
                    ) { onPlayPause() }
                }
            }
        }
    }
}

// رقم الآية: خط المصحف يرسمه داخل الزخرفة تلقائيًا
fun ayahMark(n: Int) = "\u00A0${arabicDigits(n)} "

// نص الآيات: عادي أو ملوّن بالتجويد، والآية اللي تنقرأ بالأخضر
fun ayatText(
    ayat: List<Ayah>, from: Int, to: Int, whole: Boolean, current: Int, taj: List<List<Seg>>?
): AnnotatedString = buildAnnotatedString {
    ayat.forEach { a ->
        pushStringAnnotation("ayah", a.number.toString())
        val inRange = whole || a.number in from..to
        val bg = if (a.number == current) Highlight else Color.Unspecified
        val segs = taj?.getOrNull(a.number - 1)
        if (!segs.isNullOrEmpty()) {
            withStyle(SpanStyle(background = bg)) {
                segs.forEach { s ->
                    val base = s.rule?.let { tajweedRules[it]?.color } ?: Ink
                    val c = if (inRange) base else base.copy(alpha = 0.4f)
                    withStyle(SpanStyle(color = c)) { append(s.text) }
                }
            }
        } else {
            withStyle(SpanStyle(background = bg, color = if (inRange) Ink else Faded)) { append(a.text) }
        }
        withStyle(SpanStyle(color = Gold)) {
            append(if (!segs.isNullOrEmpty()) " ﴿${arabicDigits(a.number)}﴾ " else ayahMark(a.number))
        }
        pop()
    }
}

// نص التسميع: يظهر بس اللي قلته صح، والغلط بالأحمر
fun tasmeeText(words: List<TWord>, matched: Int, errorAt: Int?): AnnotatedString = buildAnnotatedString {
    val shown = if (errorAt != null) errorAt + 1 else matched
    for (i in 0 until minOf(shown, words.size)) {
        val w = words[i]
        val color = if (i == errorAt) Wrong else Correct
        withStyle(SpanStyle(color = color)) { append(w.display) }
        val lastOfAyah = i == words.size - 1 || words[i + 1].ayah != w.ayah
        if (lastOfAyah && i != errorAt && w.ayah == 0) {
            append("\n") // البسملة في سطر لحالها
        } else if (lastOfAyah && i != errorAt) {
            withStyle(SpanStyle(color = Gold)) { append(ayahMark(w.ayah)) }
        } else {
            append(" ")
        }
    }
    if (shown == 0) withStyle(SpanStyle(color = Faded)) { append("ابدأ القراءة…") }
}

// إطار رأس السورة المزخرف
@Composable
fun SurahHeaderFrame(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .background(
                Brush.horizontalGradient(listOf(Color(0xFFD9C79C), Color(0xFFF3E9CF), Color(0xFFD9C79C))),
                RoundedCornerShape(10.dp)
            )
            .border(2.dp, Frame, RoundedCornerShape(10.dp))
            .padding(5.dp)
            .border(1.dp, Color(0xFFE9DDBB), RoundedCornerShape(7.dp)),
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("۞", fontFamily = QuranFont, fontSize = 22.sp, color = Color(0xFF9C7F43))
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .heightIn(min = 52.dp)
                    .background(Paper, RoundedCornerShape(50))
                    .border(1.dp, Frame, RoundedCornerShape(50))
                    .padding(horizontal = 22.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) { content() }
            Spacer(Modifier.weight(1f))
            Text("۞", fontFamily = QuranFont, fontSize = 22.sp, color = Color(0xFF9C7F43))
        }
    }
}

// رأس السورة بالكتابة العادية (يستخدم مع التجويد)
@Composable
fun SurahHeader(name: String) {
    SurahHeaderFrame {
        Text(
            "سُورَةُ $name", fontFamily = QuranFont, fontSize = 21.sp,
            lineHeight = 44.sp, color = Ink
        )
    }
}

@Composable
fun TasmeePanel(
    words: List<TWord>,
    matched: Int,
    errorAt: Int?,
    wrong: String,
    spoken: String,
    listening: Boolean,
    from: Int,
    to: Int,
    title: String,
    speaking: Boolean,
    paused: Boolean,
    mistakes: List<Mistake>,
    playAyah: Int,
    hasMyVoice: Boolean,
    recNote: String,
    nowPlaying: String,
    onPrevAyah: () -> Unit,
    onNextAyah: () -> Unit,
    onMyVoice: () -> Unit,
    onSheikh: () -> Unit,
    onPause: () -> Unit,
    onContinue: () -> Unit,
    onBack: () -> Unit,
    onRestart: () -> Unit,
    onEnd: () -> Unit
) {
    val done = errorAt == null && words.isNotEmpty() && matched >= words.size
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(PanelSoft)
                .clickable(onClick = onEnd)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) { Text("→ رجوع للقائمة", color = PanelText, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
        Spacer(Modifier.width(10.dp))
        Text(
            title.ifEmpty { "تسميع من آية ${arabicDigits(from)} إلى ${arabicDigits(to)}" },
            color = Yellow, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp,
            modifier = Modifier.weight(1f)
        )
    }

    LinearProgressIndicator(
        progress = { if (words.isEmpty()) 0f else matched.toFloat() / words.size },
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
        color = Highlight,
        trackColor = PanelSoft
    )
    when {
        errorAt != null -> {
            Text(
                if (speaking) "غلط، اسمع الكلمة الصحيحة…" else "أعد من الكلمة اللي قبلها أو من أول الآية وكمّل… أسمعك",
                color = Color(0xFFFF8A80), fontWeight = FontWeight.Bold, fontSize = 15.sp
            )
            if (wrong.isNotEmpty()) Text("قلت: $wrong", color = PanelText, fontSize = 14.sp)
            Text(
                "الصحيح: ${words[errorAt].display}",
                color = Highlight, fontFamily = QuranFont, fontSize = 22.sp
            )
        }
        done -> Text(
            if (mistakes.isEmpty()) "أحسنت! سمّعت المقطع كامل بدون خطأ"
            else "خلّصت المقطع، وعدد أخطائك ${arabicDigits(mistakes.size)}",
            color = if (mistakes.isEmpty()) Highlight else Yellow, fontWeight = FontWeight.Bold, fontSize = 15.sp
        )
        else -> Text(
            when {
                paused -> "موقوف مؤقتًا، اضغط متابعة وكمّل من مكانك"
                listening -> "أسمعك… اقرأ من حفظك"
                else -> "جاري التجهيز…"
            },
            color = PanelMuted, fontSize = 14.sp
        )
    }
    if (spoken.isNotEmpty() && errorAt == null && !done) {
        Text(if (spoken.startsWith("جوالك")) spoken else "سمعت: $spoken", color = PanelMuted, fontSize = 13.sp)
    }

    // ===== سجل الأخطاء =====
    Text(
        if (mistakes.isEmpty()) "الأخطاء: ٠" else "الأخطاء: ${arabicDigits(mistakes.size)}",
        color = if (mistakes.isEmpty()) Highlight else Color(0xFFFF8A80),
        fontWeight = FontWeight.ExtraBold, fontSize = 15.sp
    )
    mistakes.forEachIndexed { i, m ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${arabicDigits(i + 1)}. ${if (m.surah.isNotEmpty()) "${m.surah} " else ""}${if (m.ayah == 0) "البسملة" else "آية ${arabicDigits(m.ayah)}"}:  ",
                color = PanelMuted, fontSize = 13.sp
            )
            if (m.said.isNotEmpty()) {
                Text("قلت «${m.said}»", color = Color(0xFFFF8A80), fontSize = 13.sp)
                Text("  ←  ", color = PanelMuted, fontSize = 13.sp)
            }
            Text("الصحيح ", color = PanelMuted, fontSize = 13.sp)
            Text(m.correct, color = Highlight, fontFamily = QuranFont, fontSize = 17.sp)
        }
    }

    // ===== أزرار التحكم: دائرة التشغيل/الإيقاف المؤقت ومكتوب تحتها =====
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!done) {
            val running = !paused && (listening || speaking)
            CircleAction(
                symbol = if (running) "❚❚" else "▶",
                label = if (running) "إيقاف مؤقت" else "تشغيل",
                big = true,
                onClick = if (running) onPause else onContinue
            )
        }
        TasmeeButton("الآية السابقة", Modifier.weight(1f), onBack)
        TasmeeButton("من البداية", Modifier.weight(1f), onRestart)
    }
}

// لوحة التسميع بالتجويد
@Composable
fun TajweedPracticePanel(
    ayah: Int, from: Int, to: Int,
    recording: Boolean, hasRec: Boolean, nowPlaying: String,
    onRecord: () -> Unit, onYou: () -> Unit, onSheikh: () -> Unit, onBoth: () -> Unit,
    onPrev: () -> Unit, onNext: () -> Unit, onEnd: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(PanelSoft)
                .clickable(onClick = onEnd)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) { Text("→ رجوع للقائمة", color = PanelText, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
        Spacer(Modifier.width(10.dp))
        Text(
            "تسميع بالتجويد · " + if (ayah == 0) "البسملة" else "آية ${arabicDigits(ayah)} من ${arabicDigits(to)}",
            color = Yellow, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, modifier = Modifier.weight(1f)
        )
    }
    Text(
        when {
            recording -> "يسجّل الحين… اقرأ الآية بتجويد، وإذا خلّصت اضغط إيقاف التسجيل"
            nowPlaying == "tjyou" -> "تسمع صوتك الحين…"
            nowPlaying == "tjsheikh" -> "تسمع الشيخ الحصري الحين… قارن نطقه بنطقك"
            hasRec -> "قارن صوتك بصوت الشيخ: المدود، الغنة، القلقلة، ومخارج الحروف"
            else -> "اضغط تسجيل واقرأ الآية بتجويد، وبعدها تسمع صوتك ثم صوت الشيخ"
        },
        color = if (recording) Color(0xFFFF8A80) else PanelMuted, fontSize = 14.sp
    )
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Top
    ) {
        CircleAction("◀", "السابقة", big = false, onClick = onPrev)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(if (recording) Color(0xFFC62828) else Yellow)
                    .clickable(onClick = onRecord),
                contentAlignment = Alignment.Center
            ) { Text(if (recording) "■" else "●", color = if (recording) Color.White else Color(0xFFC62828), fontSize = 26.sp) }
            Spacer(Modifier.height(3.dp))
            Text(if (recording) "إيقاف التسجيل" else if (hasRec) "أعد التسجيل" else "تسجيل", color = PanelMuted, fontSize = 11.sp)
        }
        CircleAction("▶", "التالية", big = false, onClick = onNext)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TasmeeButton("صوتي", Modifier.weight(1f), onYou)
        TasmeeButton("الشيخ", Modifier.weight(1f), onSheikh)
        TasmeeButton("صوتي ثم الشيخ", Modifier.weight(1.3f), onBoth)
    }
}

// تبويب صغير في اللوحة السوداء
@Composable
fun ModeTab(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (on) Yellow else PanelSoft)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(label, color = if (on) InkDark else PanelText, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1) }
}

// اختيار سورة من قائمة
@Composable
fun SurahPicker(label: String, value: Surah, modifier: Modifier, onPick: (Surah) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(label, color = PanelMuted, fontSize = 12.sp)
        Box {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, Color(0xFF5A4E2C), RoundedCornerShape(12.dp))
                    .clickable { open = true }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart
            ) { Text("${value.name} ▾", color = PanelText, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                juzAmma.forEach { s ->
                    DropdownMenuItem(
                        text = { Text("${arabicDigits(s.number)}. ${s.name}") },
                        onClick = { open = false; onPick(s) }
                    )
                }
            }
        }
    }
}

// زر دائري ومكتوب تحته وش يسوي
@Composable
fun CircleAction(symbol: String, label: String, big: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(if (big) 60.dp else 46.dp)
                .clip(CircleShape)
                .background(if (big) Yellow else PanelSoft)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Text(
                symbol, color = if (big) InkDark else PanelText,
                fontSize = if (big) 22.sp else 18.sp, fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(label, color = PanelMuted, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
fun TasmeeButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.height(46.dp),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 4.dp),
        colors = ButtonDefaults.buttonColors(containerColor = PanelSoft, contentColor = PanelText)
    ) { Text(label, fontWeight = FontWeight.Bold, maxLines = 1) }
}

@Composable
fun ToggleChip(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (on) Yellow else PaperSoftBtn)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (on) InkDark else Ink) }
}

@Composable
fun ZoomButton(label: String, bg: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(label, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = if (bg == Yellow) InkDark else Ink) }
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

fun mmss(ms: Long): String {
    val t = (ms / 1000).coerceAtLeast(0)
    return arabicDigits((t / 60).toInt()) + ":" + arabicDigits((t % 60).toInt()).padStart(2, '٠')
}

// شريط التشغيل تحت: السورة والآية والقارئ، وأزرار السابق والتشغيل والتالي، وشريط تقدر تسحبه
@Composable
fun MiniPlayer(
    title: String, reciter: String, playing: Boolean,
    posMs: Long, durMs: Long, index: Int, count: Int, sleepLeftMin: Int,
    onPrev: () -> Unit, onPlayPause: () -> Unit, onNext: () -> Unit,
    onSeek: (Long) -> Unit, onStop: () -> Unit
) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Panel)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = PanelText, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1)
                Text(
                    reciter + (if (count > 1) " · ${arabicDigits(index + 1)} من ${arabicDigits(count)}" else "") +
                        (if (sleepLeftMin > 0) " · ⏱ ${arabicDigits(sleepLeftMin)} د" else ""),
                    color = PanelMuted, fontSize = 12.sp, maxLines = 1
                )
            }
            MiniBtn("⏭", onPrev) // في العربي: اليمين = السابق
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(Yellow).clickable(onClick = onPlayPause),
                contentAlignment = Alignment.Center
            ) { Text(if (playing) "❚❚" else "▶", color = InkDark, fontWeight = FontWeight.Black, fontSize = 18.sp) }
            Spacer(Modifier.width(6.dp))
            MiniBtn("⏮", onNext)
            Spacer(Modifier.width(6.dp))
            MiniBtn("■", onStop)
        }
        if (durMs > 0) {
            val frac = dragging ?: (posMs.toFloat() / durMs).coerceIn(0f, 1f)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(mmss((frac * durMs).toLong()), color = PanelMuted, fontSize = 11.sp)
                Slider(
                    value = frac,
                    onValueChange = { dragging = it },
                    onValueChangeFinished = { dragging?.let { onSeek((it * durMs).toLong()) }; dragging = null },
                    modifier = Modifier.weight(1f).height(28.dp).padding(horizontal = 6.dp),
                    colors = SliderDefaults.colors(thumbColor = Yellow, activeTrackColor = Yellow, inactiveTrackColor = PanelSoft)
                )
                Text(mmss(durMs), color = PanelMuted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun MiniBtn(symbol: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(PanelSoft).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(symbol, color = PanelText, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
}

@Composable
fun SettingRow(label: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
        Spacer(Modifier.height(6.dp))
        content()
    }
}

@Composable
fun SetChip(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (on) Yellow else PaperSoftBtn)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) { Text(label, color = if (on) InkDark else Ink, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Medium, fontSize = 14.sp) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsDialog(
    reciter: Reciter, onReciter: (Reciter) -> Unit,
    fontSize: Float, onFontSize: (Float) -> Unit,
    startLast: Boolean, onStartLast: (Boolean) -> Unit,
    loop: Boolean, onLoop: (Boolean) -> Unit,
    announce: Boolean, onAnnounce: (Boolean) -> Unit,
    sleepLeftMin: Int, onSleep: (Int) -> Unit,
    speed: Float, onSpeed: (Float) -> Unit,
    ayahRepeat: Int, onAyahRepeat: (Int) -> Unit,
    themeMode: Int, onTheme: (Int) -> Unit,
    remind: Boolean, remindH: Int, onRemind: (Boolean, Int) -> Unit,
    onFeature: (String) -> Unit,
    onVoiceSearch: () -> Unit,
    dueCount: Int,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // التحميل بدون إنترنت
    var dlReciter by remember { mutableStateOf(reciter) }
    var dlCount by remember(dlReciter) { mutableStateOf(OfflineAudio.downloadedCount(dlReciter)) }
    var dlRunning by remember { mutableStateOf(false) }
    var dlCancel by remember { mutableStateOf(false) }
    var dlNote by remember { mutableStateOf("") }
    val pm = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
    var batteryOk by remember { mutableStateOf(pm.isIgnoringBatteryOptimizations(context.packageName)) }
    val batteryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        batteryOk = pm.isIgnoringBatteryOptimizations(context.packageName)
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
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
                    Text("الإعدادات", fontSize = 22.sp, fontWeight = FontWeight.Black, color = Ink, modifier = Modifier.weight(1f))
                    SetChip("تم", true, onClose)
                }
                Spacer(Modifier.height(8.dp))

                // أدوات الحفظ
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SetChip("🗺 خريطة حفظي", false) { onFeature("hifz") }
                    SetChip("📅 مراجعة اليوم" + if (dueCount > 0) " (${arabicDigits(dueCount)})" else "", dueCount > 0) { onFeature("review") }
                    SetChip("❌ أخطائي", false) { onFeature("mistakes") }
                    SetChip("🔎 ابحث عن آية بصوتك", false) { onVoiceSearch() }
                }
                Spacer(Modifier.height(6.dp))

                SettingRow("القارئ") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        reciters.forEach { r -> SetChip(r.name, r == reciter) { onReciter(r) } }
                    }
                }
                SettingRow("حجم الخط") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SetChip("−", false) { onFontSize(fontSize - 2f) }
                        Text(
                            "${arabicDigits((fontSize / 26f * 100).toInt())}٪",
                            modifier = Modifier.padding(horizontal = 16.dp), fontWeight = FontWeight.Bold, color = Ink
                        )
                        SetChip("+", false) { onFontSize(fontSize + 2f) }
                        Spacer(Modifier.width(12.dp))
                        SetChip("الأصلي", false) { onFontSize(26f) }
                    }
                }
                SettingRow("سرعة القراءة") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f).forEach { v ->
                            SetChip(if (v == 1f) "عادي" else "×" + arabicDigits0(v), speed == v) { onSpeed(v) }
                        }
                    }
                }
                SettingRow("تكرار كل آية قبل ما ينتقل للي بعدها") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 3, 5, 7, 10).forEach { n ->
                            SetChip(if (n == 1) "مرة" else "${arabicDigits(n)} مرات", ayahRepeat == n) { onAyahRepeat(n) }
                        }
                    }
                }
                SettingRow("الوضع") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SetChip("حسب الجوال", themeMode == 0) { onTheme(0) }
                        SetChip("☀ فاتح", themeMode == 1) { onTheme(1) }
                        SetChip("🌙 ليلي", themeMode == 2) { onTheme(2) }
                    }
                }
                SettingRow("الصوت بدون إنترنت") {
                    Text("حمّل صوت القارئ للجزء كامل مرة وحدة، وبعدها يقرأ بدون إنترنت (مفيد في السيارة)", color = Muted, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        reciters.forEach { r -> SetChip(r.name, r == dlReciter) { if (!dlRunning) dlReciter = r } }
                    }
                    Spacer(Modifier.height(6.dp))
                    val (have, all) = dlCount
                    Text(
                        if (dlRunning) "جاري التحميل… ${arabicDigits(have)} من ${arabicDigits(all)}"
                        else if (have >= all) "✓ ${dlReciter.name} محمّل كامل" else "محمّل ${arabicDigits(have)} من ${arabicDigits(all)} ملف",
                        color = if (have >= all) Correct else Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp
                    )
                    if (dlNote.isNotEmpty()) Text(dlNote, color = Wrong, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (dlRunning) SetChip("إيقاف التحميل", true) { dlCancel = true }
                        else {
                            if (have < all) SetChip("⬇ تحميل", true) {
                                dlRunning = true; dlCancel = false; dlNote = ""
                                val r = dlReciter
                                scope.launch {
                                    val failed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        OfflineAudio.download(r, { dlCancel }) { d, t ->
                                            if (d % 5 == 0 || d == t) dlCount = OfflineAudio.downloadedCount(r)
                                        }
                                    }
                                    dlCount = OfflineAudio.downloadedCount(r)
                                    dlRunning = false
                                    if (failed > 0) dlNote = "ما تحمّل ${arabicDigits(failed)} ملف، تأكد من الإنترنت واضغط تحميل مرة ثانية"
                                }
                            }
                            if (have > 0) SetChip("🗑 حذف", false) { OfflineAudio.deleteAll(dlReciter); dlCount = OfflineAudio.downloadedCount(dlReciter) }
                        }
                    }
                }
                SettingRow("تذكير يومي بالمراجعة") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SetChip("بدون", !remind) { onRemind(false, remindH) }
                        SetChip("يذكّرني", remind) { onRemind(true, remindH) }
                    }
                    if (remind) {
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(5 to "٥ الفجر", 7 to "٧ الصبح", 13 to "١ الظهر", 17 to "٥ العصر", 20 to "٨ الليل", 22 to "١٠ الليل").forEach { (h, l) ->
                                SetChip(l, remindH == h) { onRemind(true, h) }
                            }
                        }
                    }
                }
                SettingRow("لما تفتح التطبيق") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SetChip("سورة الناس", !startLast) { onStartLast(false) }
                        SetChip("آخر سورة فتحتها", startLast) { onStartLast(true) }
                    }
                }
                SettingRow("التكرار") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SetChip("يكرر لين أوقفه", loop) { onLoop(true) }
                        SetChip("مرة وحدة", !loop) { onLoop(false) }
                    }
                }
                SettingRow("اسم السورة قبل كل سورة (عدة سور)") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SetChip("ينطقه", announce) { onAnnounce(true) }
                        SetChip("بدون", !announce) { onAnnounce(false) }
                    }
                }
                SettingRow("مؤقت الإيقاف" + if (sleepLeftMin > 0) " · باقي ${arabicDigits(sleepLeftMin)} دقيقة" else "") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SetChip("بدون", sleepLeftMin == 0) { onSleep(0) }
                        listOf(15, 30, 45, 60, 90).forEach { m -> SetChip("${arabicDigits(m)} د", false) { onSleep(m) } }
                    }
                }
                SettingRow("التشغيل مع قفل الشاشة") {
                    Text(
                        if (batteryOk) "✓ التطبيق مسموح له يشتغل في الخلفية"
                        else "بعض الجوالات توقف التطبيقات لتوفير البطارية. اسمح له عشان ما يوقف وأنت قافل الشاشة أو في السيارة",
                        color = if (batteryOk) Correct else Muted, fontSize = 13.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!batteryOk) SetChip("السماح بالتشغيل في الخلفية", true) {
                            try {
                                batteryLauncher.launch(
                                    Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                                        .setData(android.net.Uri.parse("package:" + context.packageName))
                                )
                            } catch (e: Exception) {
                                batteryLauncher.launch(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }
                        }
                        SetChip("إعدادات التطبيق في الجوال", false) {
                            context.startActivity(
                                Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                    .setData(android.net.Uri.parse("package:" + context.packageName))
                            )
                        }
                    }
                    Text(
                        "في جوالات شاومي: من إعدادات التطبيق فعّل «التشغيل التلقائي» وخلّ «توفير البطارية» على «بلا قيود»",
                        color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)
                    )
                }
                val version = remember {
                    try { context.packageManager.getPackageInfo(context.packageName, 0).versionName } catch (e: Exception) { "" }
                }
                Text("جزء عمّ · الإصدار $version", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
            }
        }
    }
}


fun arabicDigits0(v: Float): String {
    val t = if (v == v.toInt().toFloat()) v.toInt().toString() else v.toString()
    return t.map { if (it in '0'..'9') '٠' + (it - '0') else if (it == '.') '٫' else it }.joinToString("")
}

// وضع الإخفاء: الآيات مخفية، وأنت تكشفها كلمة كلمة أو آية آية
@Composable
fun HidePanel(
    shown: Int, total: Int,
    onWord: () -> Unit, onAyah: () -> Unit, onBack: () -> Unit,
    onAll: () -> Unit, onHideAll: () -> Unit, onEnd: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).background(PanelSoft).clickable(onClick = onEnd)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) { Text("→ رجوع للقائمة", color = PanelText, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
            Spacer(Modifier.width(10.dp))
            Text("الآيات مخفية · اقرأ من حفظك واكشف لما تحتاج", color = Yellow, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(PanelSoft)) {
            Box(Modifier.fillMaxWidth(if (total == 0) 0f else shown.toFloat() / total).fillMaxHeight().background(Yellow))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ModeTab("اكشف كلمة", true, Modifier.weight(1f), onWord)
            ModeTab("اكشف آية", false, Modifier.weight(1f), onAyah)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ModeTab("رجّع كلمة", false, Modifier.weight(1f), onBack)
            ModeTab("اكشف الكل", false, Modifier.weight(1f), onAll)
            ModeTab("خبّ الكل", false, Modifier.weight(1f), onHideAll)
        }
    }
}
