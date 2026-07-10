package com.example.mfewebview

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Native text-to-speech bridge exposed to the WebView as `window.BankTTS`.
 *
 * Android System WebView does not implement the Web Speech synthesis API, so the
 * web app's read-aloud feature has nothing to call there. This bridge wires
 * [TextToSpeech] up to the same web provider contract the app expects: JS calls
 * [speak]/[stop]/[getVoicesJson], and we push lifecycle + voice-list events back
 * by invoking a single global the web side installs (`window.__bankTTS.emit`).
 *
 * TTS output needs no runtime permission. Voice enumeration on Android 11+
 * requires the `TTS_SERVICE` package-visibility `<queries>` entry in the manifest.
 */
class TtsBridge(
    context: Context,
    private val webView: WebView,
) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    private var tts: TextToSpeech? = null
    private var ready = false

    /** Cached voice snapshot, refreshed on init; served synchronously to JS. */
    private var voices: List<VoiceInfo> = emptyList()

    private data class VoiceInfo(val voiceURI: String, val name: String, val lang: String)

    /** Create the engine. Safe to call once from the hosting activity. */
    fun init() {
        if (tts == null) tts = TextToSpeech(appContext, this)
    }

    override fun onInit(status: Int) {
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) return
        ready = true

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = emitLifecycle("start", utteranceId)
            override fun onDone(utteranceId: String?) = emitLifecycle("end", utteranceId)

            @Deprecated("Deprecated in Java", ReplaceWith("onError(utteranceId, -1)"))
            override fun onError(utteranceId: String?) = emitLifecycle("error", utteranceId)
            override fun onError(utteranceId: String?, errorCode: Int) =
                emitLifecycle("error", utteranceId)
        })

        voices = runCatching {
            engine.voices.orEmpty().map { v ->
                // Web Speech keys voices by `voiceURI`; native voices are keyed by
                // their unique `name`, so we surface that as the voiceURI.
                VoiceInfo(
                    voiceURI = v.name,
                    name = v.name,
                    lang = v.locale.toLanguageTag(),
                )
            }
        }.getOrDefault(emptyList())

        emitVoices()
    }

    // --- JS → Native (invoked on a binder thread, never the main thread) ---

    @JavascriptInterface
    fun speak(
        text: String,
        lang: String,
        rate: Double,
        pitch: Double,
        volume: Double,
        voiceURI: String,
        utteranceId: String,
    ) {
        // JavascriptInterface methods run on a binder thread; TTS mutations must
        // be marshaled to the main thread.
        main.post {
            val engine = tts ?: return@post
            if (!ready) return@post

            engine.setSpeechRate(rate.toFloat())
            // Android silently ignores a pitch of 0 or less.
            engine.setPitch(pitch.coerceAtLeast(0.1).toFloat())

            val voice = if (voiceURI.isNotEmpty()) {
                engine.voices.orEmpty().firstOrNull { it.name == voiceURI }
            } else null
            if (voice != null) {
                engine.voice = voice
            } else if (lang.isNotEmpty()) {
                engine.language = Locale.forLanguageTag(lang)
            }

            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.toFloat())
            }
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        }
    }

    @JavascriptInterface
    fun stop() {
        main.post { tts?.stop() }
    }

    @JavascriptInterface
    fun getVoicesJson(): String {
        val array = JSONArray()
        voices.forEach { v ->
            array.put(
                JSONObject()
                    .put("voiceURI", v.voiceURI)
                    .put("name", v.name)
                    .put("lang", v.lang),
            )
        }
        return array.toString()
    }

    // --- Native → JS ---

    private fun emitLifecycle(type: String, utteranceId: String?) {
        val obj = JSONObject().put("type", type).put("id", utteranceId ?: "")
        emit(obj)
    }

    private fun emitVoices() {
        val array = JSONArray()
        voices.forEach { v ->
            array.put(
                JSONObject()
                    .put("voiceURI", v.voiceURI)
                    .put("name", v.name)
                    .put("lang", v.lang),
            )
        }
        emit(JSONObject().put("type", "voices").put("voices", array))
    }

    /** Post a JSON object into the web provider. `org.json` output is a valid JS
     *  literal, so it can be inlined straight into `evaluateJavascript`. */
    private fun emit(obj: JSONObject) {
        webView.post {
            // The WebView may have been destroyed while an async TTS callback was
            // in flight; evaluateJavascript on a dead WebView throws.
            runCatching {
                webView.evaluateJavascript(
                    "window.__bankTTS && window.__bankTTS.emit($obj)",
                    null,
                )
            }
        }
    }

    /** Release the engine. Call from the activity's onDestroy. */
    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        ready = false
    }
}
