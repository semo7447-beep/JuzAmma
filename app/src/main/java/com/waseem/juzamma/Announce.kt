package com.waseem.juzamma

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.coroutines.resume

// يسجّل ملف صوت يقول "سورة كذا" بمحرك النطق في الجوال، عشان يتشغل قبل السورة.
// إذا الجوال ما فيه نطق عربي يرجع null، والتطبيق يكمل بدون ما يقول الاسم.
suspend fun synthSurahName(context: Context, tts: TextToSpeech?, s: Surah): File? {
    if (tts == null) return null
    val dir = File(context.cacheDir, "announce").apply { mkdirs() }
    val file = File(dir, "surah_${s.number}_v2.wav")
    if (file.exists() && file.length() > 1000) return file
    val id = "surah_${s.number}"
    val ok = withTimeoutOrNull(6000) {
        suspendCancellableCoroutine { cont ->
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    if (utteranceId == id && cont.isActive) cont.resume(true)
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (utteranceId == id && cont.isActive) cont.resume(false)
                }
            })
            val r = tts.synthesizeToFile(announceText(s), Bundle(), file, id)
            if (r != TextToSpeech.SUCCESS && cont.isActive) cont.resume(false)
        }
    } ?: false
    return if (ok && file.exists() && file.length() > 1000) file else null
}
