package com.waseem.juzamma

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.LinkedBlockingQueue
import kotlin.math.abs

// يسجّل صوتك وأنت تسمّع، ونفس الصوت يوصل لخدمة التعرّف على الكلام عن طريق "أنبوب".
// كذا الميكروفون يفتحه التطبيق مرة وحدة، والتسجيل والتسميع يشتغلون مع بعض.
// يحتاج أندرويد ١٣ أو أحدث (خاصية تمرير الصوت للتعرّف على الكلام).
class TasmeeRecorder(private val file: File) {
    companion object {
        const val RATE = 16000
        const val FRAME = 320 // ٢٠ms
        const val FRAME_MS = 20
        val supported: Boolean get() = Build.VERSION.SDK_INT >= 33
    }

    @Volatile private var running = false
    // نموذج القرآن داخل التطبيق: نعطيه الصوت أول بأول
    @Volatile var listener: ((ShortArray, Int) -> Unit)? = null
    // الصوت يروح للأنبوب عن طريق طابور وخيط لحاله، عشان التسجيل ما يوقف أبدًا لو خدمة التعرّف وقفت تقرأ
    @Volatile private var pipeQueue: LinkedBlockingQueue<ByteArray>? = null
    private var lastReadSide: ParcelFileDescriptor? = null
    // آخر ٣ ثواني من الصوت: لما يرجع التطبيق يسمع، نعطيه الكلام اللي قلته وهو يجهّز
    private val ring = ArrayDeque<Pair<Long, ByteArray>>()
    @Volatile private var gapAt = -1L
    // قوة الصوت لكل ٢٠ms: نستخدمها عشان نلقى الوقفات بين الآيات
    private val rmsFrames = ArrayList<Float>()
    private var frameSum = 0.0
    private var frameCount = 0
    fun rms(): FloatArray = synchronized(rmsFrames) { rmsFrames.toFloatArray() }
    @Volatile var samples = 0L
        private set
    @Volatile var loudSamples = 0L // عشان نعرف إذا التسجيل فعلًا فيه صوت
        private set
    private var thread: Thread? = null
    private var record: AudioRecord? = null

    val positionMs: Long get() = samples * 1000 / RATE
    val hasSound: Boolean get() = loudSamples > RATE / 2

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(min, RATE))
        } catch (e: Exception) { return false }
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return false }
        record = rec
        file.parentFile?.mkdirs()
        val out = FileOutputStream(file)
        out.write(ByteArray(44)) // مكان رأس ملف الصوت، نكتبه في الآخر
        samples = 0; loudSamples = 0
        running = true
        rec.startRecording()
        thread = Thread {
            val buf = ShortArray(1024)
            val bytes = ByteArray(2048)
            while (running) {
                val n = rec.read(buf, 0, buf.size)
                if (n <= 0) continue
                for (i in 0 until n) {
                    val v = buf[i].toInt()
                    bytes[2 * i] = (v and 0xff).toByte()
                    bytes[2 * i + 1] = ((v shr 8) and 0xff).toByte()
                    if (abs(v) > 1200) loudSamples++
                    frameSum += v.toDouble() * v
                    if (++frameCount == FRAME) {
                        synchronized(rmsFrames) { rmsFrames += Math.sqrt(frameSum / FRAME).toFloat() }
                        frameSum = 0.0; frameCount = 0
                    }
                }
                out.write(bytes, 0, 2 * n)
                try { listener?.invoke(buf, n) } catch (e: Exception) { }
                val chunk = bytes.copyOf(2 * n)
                synchronized(ring) {
                    ring.addLast(samples to chunk)
                    while (ring.isNotEmpty() && samples - ring.first().first > RATE * 3L) ring.removeFirst()
                }
                samples += n
                pipeQueue?.offer(chunk)
            }
            out.close()
        }.also { it.start() }
        return true
    }

    // خدمة التعرّف خلصت جلستها: من هنا نحفظ الصوت عشان الجلسة الجاية
    fun markGap() { if (running && gapAt < 0) gapAt = samples }

    // أنبوب جديد لكل جلسة استماع: نعطي طرف القراءة لخدمة التعرّف على الكلام
    // preroll = نبدأ الأنبوب بالكلام اللي انقال بين الجلستين، عشان ما تضيع أول كلمة
    fun newPipe(preroll: Boolean): ParcelFileDescriptor? {
        if (!running) return null
        closePipe()
        return try {
            val (readSide, writeSide) = ParcelFileDescriptor.createPipe()
            val q = LinkedBlockingQueue<ByteArray>()
            val from = gapAt
            gapAt = -1L
            if (preroll && from >= 0) synchronized(ring) {
                val min = maxOf(from, samples - RATE * 5L / 2)
                ring.filter { (start, b) -> start + b.size / 2 > min }.forEach { q.offer(it.second) }
            }
            Thread {
                val out = ParcelFileDescriptor.AutoCloseOutputStream(writeSide)
                try {
                    while (true) {
                        val c = q.take()
                        if (c.isEmpty()) break
                        out.write(c)
                    }
                } catch (e: Exception) { }
                try { out.close() } catch (e: Exception) { }
            }.apply { isDaemon = true }.start()
            pipeQueue = q
            lastReadSide = readSide
            readSide
        } catch (e: Exception) { null }
    }

    fun closePipe() {
        pipeQueue?.offer(ByteArray(0))
        pipeQueue = null
        // نسخة القراءة اللي عندنا من الجلسة اللي قبل: نسكّرها عشان خيط الكتابة يوقف إذا الخدمة سكّرت نسختها
        try { lastReadSide?.close() } catch (e: Exception) { }
        lastReadSide = null
    }

    fun stop() {
        if (!running) return
        running = false
        closePipe()
        try { thread?.join(1500) } catch (e: Exception) { }
        try { record?.stop() } catch (e: Exception) { }
        record?.release(); record = null
        writeWavHeader()
    }

    private fun writeWavHeader() {
        if (!file.exists()) return
        val dataLen = file.length() - 44
        RandomAccessFile(file, "rw").use { f ->
            fun int(v: Long) { f.write(byteArrayOf((v and 0xff).toByte(), ((v shr 8) and 0xff).toByte(), ((v shr 16) and 0xff).toByte(), ((v shr 24) and 0xff).toByte())) }
            fun short(v: Int) { f.write(byteArrayOf((v and 0xff).toByte(), ((v shr 8) and 0xff).toByte())) }
            f.seek(0)
            f.write("RIFF".toByteArray()); int(36 + dataLen); f.write("WAVE".toByteArray())
            f.write("fmt ".toByteArray()); int(16); short(1); short(1); int(RATE.toLong()); int(RATE * 2L); short(2); short(16)
            f.write("data".toByteArray()); int(dataLen)
        }
    }
}
