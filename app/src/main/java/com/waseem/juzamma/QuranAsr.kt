package com.waseem.juzamma

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineZipformerCtcModelConfig
import org.json.JSONObject

// نموذج مدرّب على تلاوة القرآن، يشتغل داخل الجوال بدون إنترنت.
// يسمع الحروف نفسها (مثل الذال والزاي)، مو بس الكلمات المعروفة.
class QuranAsr private constructor(
    private val rec: OfflineRecognizer,
    private val spelling: Map<String, String>
) {
    companion object {
        @Volatile private var instance: QuranAsr? = null
        @Volatile var failed = false
            private set
        @Volatile private var loading = false

        fun get(): QuranAsr? = instance

        fun load(context: Context) {
            if (instance != null || failed || loading) return
            loading = true
            val app = context.applicationContext
            Thread {
                try {
                    val files = app.assets.list("quran-asr")?.toSet() ?: emptySet()
                    if ("model.int8.onnx" !in files || "tokens.txt" !in files) { failed = true; return@Thread }
                    val cfg = OfflineRecognizerConfig().apply {
                        featConfig = FeatureConfig().apply { sampleRate = TasmeeRecorder.RATE; featureDim = 80 }
                        modelConfig = OfflineModelConfig().apply {
                            zipformerCtc = OfflineZipformerCtcModelConfig("quran-asr/model.int8.onnx")
                            tokens = "quran-asr/tokens.txt"
                            numThreads = 2
                        }
                        decodingMethod = "greedy_search"
                    }
                    val sp = HashMap<String, String>()
                    if ("spelling.json" in files) {
                        val o = JSONObject(app.assets.open("quran-asr/spelling.json").bufferedReader().readText())
                        o.keys().forEach { k -> sp[quranKey(k)] = o.getString(k) }
                    }
                    val asr = QuranAsr(OfflineRecognizer(app.assets, cfg), sp)
                    instance = asr
                    Log.w("QuranAsr", "ready")
                    // فحص: إذا فيه ملف صوت تجريبي (نحطه في فحص المحاكي) نحلله ونكتب النتيجة
                    val test = java.io.File(app.getExternalFilesDir(null), "asr-test.wav")
                    if (test.exists()) {
                        val b = test.readBytes()
                        val n = (b.size - 44) / 2
                        val f = FloatArray(n) { i ->
                            ((b[44 + 2 * i].toInt() and 0xff) or (b[45 + 2 * i].toInt() shl 8)).toShort() / 32768f
                        }
                        val t0 = System.currentTimeMillis()
                        val text = asr.transcribe(f)
                        Log.w("QuranAsr", "test ${n / 16}ms audio in ${System.currentTimeMillis() - t0}ms: $text")
                    }
                } catch (t: Throwable) {
                    Log.e("QuranAsr", "failed", t)
                    failed = true
                } finally {
                    loading = false
                }
            }.apply { isDaemon = true }.start()
        }
    }

    // يحوّل الصوت لكلام، والكلمات بالرسم العثماني نرجعها للإملاء العادي
    @Synchronized
    fun transcribe(samples: FloatArray): String {
        if (samples.isEmpty()) return ""
        val s = rec.createStream()
        return try {
            s.acceptWaveform(samples, TasmeeRecorder.RATE)
            rec.decode(s)
            rec.getResult(s).text.replace('▁', ' ').trim().split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
                .joinToString(" ") { w -> spelling[quranKey(w)] ?: w }
        } finally {
            s.release()
        }
    }
}

// يسمعك وأنت تقرأ: كل نص ثانية تقريبًا يحلل الكلام من بداية الجلسة لين الحين،
// ويعطي نتيجة مؤقتة، وأول ما توقف (وقفة بين الآيات) يعطي النتيجة النهائية ويبدأ جلسة جديدة.
class LiveListener(private val asr: QuranAsr, private val onText: (String, Boolean) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private val lock = Object()
    private var seg = FloatArray(TasmeeRecorder.RATE * 20)
    private var segLen = 0
    private var speechFrames = 0
    private var silentFrames = 0
    private var noise = 300.0
    private var decodedLen = 0
    private var frameSum = 0.0
    private var frameN = 0
    private val frameRms = ArrayList<Float>() // قوة الصوت لكل ٢٠ms في الجلسة الحالية
    @Volatile private var active = false
    @Volatile private var running = true
    private var generation = 0

    private val worker = Thread {
        while (running) {
            try { Thread.sleep(350) } catch (e: InterruptedException) { break }
            if (active) tick()
        }
    }.apply { isDaemon = true; start() }

    // يوصله الصوت من المسجّل
    fun feed(buf: ShortArray, n: Int) {
        if (!active) return
        synchronized(lock) {
            if (segLen + n > seg.size) seg = seg.copyOf(seg.size * 2)
            for (i in 0 until n) {
                val v = buf[i].toDouble()
                seg[segLen++] = (v / 32768.0).toFloat()
                frameSum += v * v
                if (++frameN == TasmeeRecorder.FRAME) {
                    val rms = Math.sqrt(frameSum / frameN)
                    frameSum = 0.0; frameN = 0
                    frameRms += rms.toFloat()
                    noise = if (rms < noise) noise * 0.9 + rms * 0.1 else noise * 1.002
                    if (rms > maxOf(450.0, noise * 3.5)) { speechFrames++; silentFrames = 0 } else silentFrames++
                }
            }
        }
    }

    private fun tick() {
        val gen: Int
        val audio: FloatArray
        val final: Boolean
        synchronized(lock) {
            if (speechFrames < 8) { // ما فيه كلام للحين: نخلي آخر ثانية بس
                if (segLen > TasmeeRecorder.RATE * 2) dropTo(TasmeeRecorder.RATE)
                return
            }
            gen = generation
            val pause = silentFrames >= 35 // وقفة ٧٠٠ms بعد كلام
            val tooLong = segLen > TasmeeRecorder.RATE * 12
            if (pause || tooLong) {
                // نقص عند أهدأ نقطة في آخر ثانيتين لو الجلسة طويلة بدون وقفة
                val cut = if (pause) segLen else quietestCut()
                audio = seg.copyOf(cut)
                dropTo(segLen - cut)
                speechFrames = if (pause) 0 else speechFrames.coerceAtMost(8)
                silentFrames = 0
                final = true
            } else {
                if (segLen - decodedLen < TasmeeRecorder.RATE / 4) return // ما جا صوت جديد كفاية
                audio = seg.copyOf(segLen)
                final = false
            }
            decodedLen = if (final) 0 else segLen
        }
        val text = try { asr.transcribe(audio) } catch (t: Throwable) { "" }
        main.post {
            if (gen == generation && (active || final) && text.isNotEmpty()) onText(text, final)
        }
    }

    private fun quietestCut(): Int {
        val frames = frameRms.size
        val from = maxOf(0, frames - 100)
        val to = maxOf(from, frames - 10)
        var best = to
        var bestV = Float.MAX_VALUE
        for (f in from until to) {
            val v = (f until minOf(frames, f + 5)).sumOf { frameRms[it].toDouble() }.toFloat()
            if (v < bestV) { bestV = v; best = f + 2 }
        }
        return (best * TasmeeRecorder.FRAME).coerceIn(TasmeeRecorder.RATE, segLen)
    }

    // نخلي آخر keep عينة بس
    private fun dropTo(keep: Int) {
        val k = keep.coerceIn(0, segLen)
        System.arraycopy(seg, segLen - k, seg, 0, k)
        segLen = k
        val keepFrames = k / TasmeeRecorder.FRAME
        while (frameRms.size > keepFrames) frameRms.removeAt(0)
        decodedLen = 0
    }

    // keep = نكمّل بنفس الصوت اللي وصل (بعد نتيجة نهائية)، وإلا نبدأ من جديد
    fun start(keep: Boolean) {
        synchronized(lock) {
            if (!keep) {
                generation++
                segLen = 0; frameRms.clear(); speechFrames = 0; silentFrames = 0; decodedLen = 0
                frameSum = 0.0; frameN = 0
            }
        }
        active = true
    }

    fun pause() {
        active = false
        synchronized(lock) {
            generation++
            segLen = 0; frameRms.clear(); speechFrames = 0; silentFrames = 0; decodedLen = 0
        }
    }

    fun release() {
        running = false
        active = false
        worker.interrupt()
    }
}
