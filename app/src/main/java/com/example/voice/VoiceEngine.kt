package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.core.content.ContextCompat
import com.example.domain.model.VoiceConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.Normalizer
import java.util.Locale
import kotlin.math.sqrt

data class InstalledTtsVoiceInfo(
    val name: String,
    val displayLabelVi: String,
    val localeTag: String,
    val requiresNetwork: Boolean
)

class VoiceEngine(
    private val context: Context,
    private val scope: CoroutineScope
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var focusRequest: AudioFocusRequest? = null

    private val _ttsReady = MutableStateFlow(false)
    val ttsReady: StateFlow<Boolean> = _ttsReady.asStateFlow()

    private val _availableVietnameseVoices = MutableStateFlow<List<InstalledTtsVoiceInfo>>(emptyList())
    val availableVietnameseVoices: StateFlow<List<InstalledTtsVoiceInfo>> = _availableVietnameseVoices.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _micLevel = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()

    private val _hardwareEffectsStatus = MutableStateFlow("Chưa kiểm tra AEC/NS")
    val hardwareEffectsStatus: StateFlow<String> = _hardwareEffectsStatus.asStateFlow()

    private val _sttLatencyMs = MutableStateFlow(0L)
    val sttLatencyMs: StateFlow<Long> = _sttLatencyMs.asStateFlow()

    private val _ttsLatencyMs = MutableStateFlow(0L)
    val ttsLatencyMs: StateFlow<Long> = _ttsLatencyMs.asStateFlow()

    private var currentVoiceConfig = VoiceConfig()
    private var sttStartMs = 0L
    private var ttsRequestMs = 0L
    private var ampJob: Job? = null
    private var micTestJob: Job? = null
    private var ttsWatchdogJob: Job? = null
    private var listenStartJob: Job? = null
    private var manualStopListening = false
    private var activeSessionToken = 0L
    private var reconnectAttemptInTurn = 0
    private var lastPreferOfflineRequested = false
    private var lastAllowOnlineFallback = true

    var onSpeechResult: ((String) -> Unit)? = null
    var onSpeechError: ((String) -> Unit)? = null
    var onSpeechErrorDetail: ((errorCode: Int, message: String, isRecoverableSilence: Boolean) -> Unit)? = null
    var onSpeakingAmplitude: ((Float) -> Unit)? = null
    var onSpeakingFinished: (() -> Unit)? = null

    init {
        tts = TextToSpeech(context.applicationContext, this)
        checkHardwareAudioEffects()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val resPrimary = tts?.setLanguage(Locale("vi", "VN"))
            val primaryOk = resPrimary != TextToSpeech.LANG_MISSING_DATA &&
                resPrimary != TextToSpeech.LANG_NOT_SUPPORTED
            val ready = if (primaryOk) {
                true
            } else {
                val resFallback = tts?.setLanguage(Locale("vi"))
                resFallback != TextToSpeech.LANG_MISSING_DATA &&
                    resFallback != TextToSpeech.LANG_NOT_SUPPORTED
            }
            _ttsReady.value = ready
            refreshInstalledVoices()
            applyConfig(currentVoiceConfig)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                    _ttsLatencyMs.value = (System.currentTimeMillis() - ttsRequestMs).coerceAtLeast(0L)
                    startSpeakingMouthEnvelope()
                }

                override fun onDone(utteranceId: String?) {
                    stopSpeakingState(notifyFinished = true)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    stopSpeakingState(notifyFinished = true)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    stopSpeakingState(notifyFinished = true)
                }
            })
        } else {
            _ttsReady.value = false
        }
    }

    fun refreshInstalledVoices() {
        val voices: Set<Voice> = tts?.voices.orEmpty()
        val viVoices = voices.filter { it.locale.language.equals("vi", ignoreCase = true) }
            .sortedBy { it.name }
            .mapIndexed { idx, v ->
                val netLabel = if (v.isNetworkConnectionRequired) "Online" else "Offline"
                InstalledTtsVoiceInfo(
                    name = v.name,
                    displayLabelVi = "Giọng Tiếng Việt #${idx + 1} ($netLabel • ${v.name.take(18)})",
                    localeTag = v.locale.toLanguageTag(),
                    requiresNetwork = v.isNetworkConnectionRequired
                )
            }
        _availableVietnameseVoices.value = viVoices
    }

    fun applyConfig(config: VoiceConfig) {
        currentVoiceConfig = config
        tts?.setSpeechRate(config.speechRate.coerceIn(0.6f, 1.8f))
        tts?.setPitch(config.pitch.coerceIn(0.6f, 1.6f))
        if (config.selectedVoiceName.isNotBlank()) {
            tts?.voices?.firstOrNull { it.name == config.selectedVoiceName }?.let { v ->
                tts?.voice = v
            }
        }
    }

    fun speak(text: String) {
        val clean = text
            .replace(Regex("\\[\\[TOOL:.*?\\]\\]"), "")
            .replace(Regex("\\[MOOD:[A-Z_]+\\]"), "")
            .trim()
        if (clean.isBlank() || !_ttsReady.value || tts == null) {
            scope.launch(Dispatchers.Main) { onSpeakingFinished?.invoke() }
            return
        }

        // Stop active recognition so robot doesn't listen to its own speaker
        if (_isListening.value) {
            stopListening()
        }

        requestAudioFocus()
        ttsRequestMs = System.currentTimeMillis()
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, currentVoiceConfig.volume.coerceIn(0.1f, 1.0f))
        }
        val uttId = "laclac_utt_${System.currentTimeMillis()}"
        val res = tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, params, uttId) ?: TextToSpeech.ERROR
        if (res != TextToSpeech.SUCCESS) {
            stopSpeakingState(notifyFinished = true)
            return
        }
        ttsWatchdogJob?.cancel()
        ttsWatchdogJob = scope.launch {
            delay(45_000L)
            if (_isSpeaking.value) {
                tts?.stop()
                stopSpeakingState(notifyFinished = true)
            }
        }
    }

    fun stopSpeaking() {
        ttsWatchdogJob?.cancel()
        tts?.stop()
        stopSpeakingState(notifyFinished = false)
    }

    private fun stopSpeakingState(notifyFinished: Boolean) {
        ttsWatchdogJob?.cancel()
        _isSpeaking.value = false
        ampJob?.cancel()
        onSpeakingAmplitude?.invoke(0f)
        abandonAudioFocus()
        if (notifyFinished) {
            scope.launch(Dispatchers.Main) {
                onSpeakingFinished?.invoke()
            }
        }
    }

    private fun startSpeakingMouthEnvelope() {
        ampJob?.cancel()
        ampJob = scope.launch {
            var tick = 0f
            while (isActive && _isSpeaking.value) {
                tick += 0.35f
                val env = (0.35f + 0.55f * kotlin.math.abs(kotlin.math.sin(tick))).coerceIn(0.1f, 1f)
                onSpeakingAmplitude?.invoke(env)
                delay(55L)
            }
        }
    }

    fun hasRecordPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun startListening(preferOffline: Boolean = false, allowOnlineFallback: Boolean = true) {
        if (!hasRecordPermission()) {
            onSpeechError?.invoke("Chưa có quyền Micro (RECORD_AUDIO).")
            return
        }
        val onDeviceReady = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
        if (!SpeechRecognizer.isRecognitionAvailable(context) && !onDeviceReady) {
            onSpeechError?.invoke("Thiết bị chưa cài dịch vụ nhận diện giọng nói Google/Android Speech Services.")
            return
        }

        // Barge-in: interrupt robot speech when user activates mic
        if (_isSpeaking.value && currentVoiceConfig.allowBargeIn) {
            stopSpeaking()
        }

        manualStopListening = false
        reconnectAttemptInTurn = 0
        lastPreferOfflineRequested = preferOffline
        lastAllowOnlineFallback = allowOnlineFallback
        startListeningInternal(
            preferOffline = preferOffline,
            allowOnlineFallback = allowOnlineFallback,
            isRetry = false
        )
    }

    private fun startListeningInternal(
        preferOffline: Boolean,
        allowOnlineFallback: Boolean,
        isRetry: Boolean
    ) {
        listenStartJob?.cancel()
        val sessionToken = ++activeSessionToken
        listenStartJob = scope.launch(Dispatchers.Main) {
            val hadExistingRecognizer = speechRecognizer != null
            if (hadExistingRecognizer) {
                runCatching {
                    speechRecognizer?.cancel()
                    speechRecognizer?.destroy()
                }
                speechRecognizer = null
                // Give RecognitionService binder time to unbind cleanly before rebinding
                delay(160L)
            }
            if (!isActive || manualStopListening || sessionToken != activeSessionToken) return@launch

            val onDeviceAvail = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
            val useOfflineExtra = when {
                !preferOffline -> false
                allowOnlineFallback && !onDeviceAvail -> false
                isRetry && allowOnlineFallback -> false
                else -> true
            }

            val useOnDeviceRecognizer = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                onDeviceAvail &&
                isRetry &&
                (useOfflineExtra || reconnectAttemptInTurn >= MAX_SERVER_DISCONNECT_RETRIES)

            val created = runCatching {
                val recognizer = if (useOnDeviceRecognizer && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                } else {
                    SpeechRecognizer.createSpeechRecognizer(context)
                }
                recognizer.apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            if (sessionToken != activeSessionToken) return
                            reconnectAttemptInTurn = 0
                            _isListening.value = true
                            _partialTranscript.value = ""
                            sttStartMs = System.currentTimeMillis()
                        }

                        override fun onBeginningOfSpeech() {}

                        override fun onRmsChanged(rmsdB: Float) {
                            if (sessionToken != activeSessionToken) return
                            val norm = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                            _micLevel.value = norm
                        }

                        override fun onBufferReceived(buffer: ByteArray?) {}

                        override fun onEndOfSpeech() {
                            if (sessionToken != activeSessionToken) return
                            _isListening.value = false
                        }

                        override fun onError(error: Int) {
                            if (sessionToken != activeSessionToken) return
                            _isListening.value = false
                            _micLevel.value = 0f
                            _partialTranscript.value = ""
                            if (manualStopListening) {
                                manualStopListening = false
                                return
                            }
                            if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                                error == ERROR_CODE_SERVER_DISCONNECTED ||
                                error == ERROR_CODE_LANGUAGE_UNAVAILABLE
                            ) {
                                runCatching {
                                    speechRecognizer?.cancel()
                                    speechRecognizer?.destroy()
                                }
                                speechRecognizer = null
                            }

                            if (shouldAutoReconnectOnError(error, reconnectAttemptInTurn)) {
                                reconnectAttemptInTurn++
                                val retryPreferOffline = if (lastAllowOnlineFallback) false else lastPreferOfflineRequested
                                listenStartJob?.cancel()
                                listenStartJob = scope.launch(Dispatchers.Main) {
                                    delay(650L * reconnectAttemptInTurn)
                                    if (!isActive || manualStopListening || sessionToken != activeSessionToken) return@launch
                                    startListeningInternal(
                                        preferOffline = retryPreferOffline,
                                        allowOnlineFallback = lastAllowOnlineFallback,
                                        isRetry = true
                                    )
                                }
                                return
                            }

                            val isRecoverable = isRecoverableSpeechError(error)
                            val msg = mapSpeechErrorMessage(error, useOfflineExtra)
                            onSpeechErrorDetail?.invoke(error, msg, isRecoverable)
                            if (onSpeechErrorDetail == null) {
                                onSpeechError?.invoke(msg)
                            }
                        }

                        override fun onResults(results: Bundle?) {
                            if (sessionToken != activeSessionToken) return
                            reconnectAttemptInTurn = 0
                            _isListening.value = false
                            _micLevel.value = 0f
                            _sttLatencyMs.value = (System.currentTimeMillis() - sttStartMs).coerceAtLeast(0L)
                            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                            _partialTranscript.value = ""
                            if (text.isNotBlank()) {
                                onSpeechResult?.invoke(text)
                            } else {
                                onSpeechErrorDetail?.invoke(
                                    SpeechRecognizer.ERROR_NO_MATCH,
                                    "Em chưa nghe rõ, anh nói lại giúp em nhé.",
                                    true
                                ) ?: onSpeechError?.invoke("Em chưa nghe rõ, anh nói lại giúp em nhé.")
                            }
                        }

                        override fun onPartialResults(partialResults: Bundle?) {
                            if (sessionToken != activeSessionToken) return
                            val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                            if (partial.isNotBlank()) {
                                _partialTranscript.value = partial
                            }
                        }

                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                }
            }

            val recognizer = created.getOrElse { err ->
                speechRecognizer = null
                _isListening.value = false
                val msg = "Không thể khởi tạo dịch vụ nhận diện giọng nói: ${err.message ?: "Lỗi kết nối"}."
                onSpeechErrorDetail?.invoke(ERROR_CODE_SERVER_DISCONNECTED, msg, false)
                    ?: onSpeechError?.invoke(msg)
                return@launch
            }
            speechRecognizer = recognizer

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "vi-VN")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 400L)
                if (useOfflineExtra) {
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
            }
            runCatching {
                recognizer.startListening(intent)
            }.onFailure { err ->
                runCatching { recognizer.destroy() }
                if (speechRecognizer === recognizer) {
                    speechRecognizer = null
                }
                _isListening.value = false
                val msg = "Không thể bắt đầu nghe giọng nói: ${err.message ?: "Lỗi dịch vụ"}."
                onSpeechErrorDetail?.invoke(ERROR_CODE_SERVER_DISCONNECTED, msg, false)
                    ?: onSpeechError?.invoke(msg)
            }
        }
    }

    fun stopListening() {
        manualStopListening = true
        activeSessionToken++
        listenStartJob?.cancel()
        scope.launch(Dispatchers.Main) {
            runCatching {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            }
            speechRecognizer = null
            _isListening.value = false
            _micLevel.value = 0f
            _partialTranscript.value = ""
        }
    }

    fun startMicLevelTest(durationMs: Long = 5000L) {
        if (!hasRecordPermission()) {
            onSpeechError?.invoke("Chưa có quyền Micro để kiểm tra tín hiệu.")
            return
        }
        micTestJob?.cancel()
        micTestJob = scope.launch(Dispatchers.IO) {
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)

            var recorder: AudioRecord? = null
            try {
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) return@launch
                val ns = if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(recorder.audioSessionId) else null
                val aec = if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(recorder.audioSessionId) else null
                ns?.enabled = true
                aec?.enabled = true

                recorder.startRecording()
                val buf = ShortArray(minBuf / 2)
                val endAt = System.currentTimeMillis() + durationMs
                while (isActive && System.currentTimeMillis() < endAt) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read > 0) {
                        var sum = 0.0
                        for (i in 0 until read) {
                            sum += buf[i] * buf[i].toDouble()
                        }
                        val rms = sqrt(sum / read)
                        _micLevel.value = (rms / 6000.0).toFloat().coerceIn(0f, 1f)
                    }
                }
                ns?.release()
                aec?.release()
            } catch (_: SecurityException) {
            } finally {
                try {
                    recorder?.stop()
                    recorder?.release()
                } catch (_: Exception) {
                }
                _micLevel.value = 0f
            }
        }
    }

    fun matchesWakePhrase(transcript: String, wakePhrase: String, sensitivity: Float): Boolean {
        val normTranscript = normalizeVietnamese(transcript)
        val normWake = normalizeVietnamese(wakePhrase)
        if (normWake.isBlank()) return false
        if (normTranscript.contains(normWake)) return true

        val wakeWords = normWake.split(" ").filter { it.isNotBlank() }
        if (wakeWords.isEmpty()) return false
        val matchedCount = wakeWords.count { normTranscript.contains(it) }
        val ratio = matchedCount.toFloat() / wakeWords.size.toFloat()
        val threshold = (1.15f - sensitivity * 0.55f).coerceIn(0.45f, 0.95f)
        return ratio >= threshold
    }

    fun stripWakePhrase(transcript: String, wakePhrase: String): String {
        val trimmed = transcript.trim()
        val candidates = listOf(wakePhrase, "Lạc Lạc ơi", "Em bé ơi").distinct()
        for (phrase in candidates) {
            if (phrase.isNotBlank() && trimmed.contains(phrase, ignoreCase = true)) {
                return trimmed.replace(phrase, "", ignoreCase = true).trim(' ', ',', '.', '!', '?')
            }
        }
        return trimmed
    }

    private fun normalizeVietnamese(input: String): String {
        val nfd = Normalizer.normalize(input.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return nfd.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace("đ", "d")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun checkHardwareAudioEffects() {
        runCatching {
            val nsAvail = NoiseSuppressor.isAvailable()
            val aecAvail = AcousticEchoCanceler.isAvailable()
            _hardwareEffectsStatus.value = "NS: ${if (nsAvail) "Có" else "Không"} • AEC: ${if (aecAvail) "Có" else "Không"}"
        }.onFailure {
            _hardwareEffectsStatus.value = "NS/AEC: Không khả dụng"
        }
    }

    private fun requestAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .build()
            focusRequest = req
            audioManager?.requestAudioFocus(req)
        }
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { audioManager?.abandonAudioFocusRequest(it) }
        }
    }

    fun release() {
        activeSessionToken++
        listenStartJob?.cancel()
        micTestJob?.cancel()
        ttsWatchdogJob?.cancel()
        ampJob?.cancel()
        tts?.stop()
        tts?.shutdown()
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
    }

    companion object {
        const val ERROR_CODE_TOO_MANY_REQUESTS = 10
        const val ERROR_CODE_SERVER_DISCONNECTED = 11
        const val ERROR_CODE_LANGUAGE_NOT_SUPPORTED = 12
        const val ERROR_CODE_LANGUAGE_UNAVAILABLE = 13
        const val ERROR_CODE_CANNOT_CHECK_SUPPORT = 14
        const val MAX_SERVER_DISCONNECT_RETRIES = 2

        fun shouldAutoReconnectOnError(errorCode: Int, attemptsSoFar: Int): Boolean {
            return errorCode == ERROR_CODE_SERVER_DISCONNECTED &&
                attemptsSoFar < MAX_SERVER_DISCONNECT_RETRIES
        }

        fun isRecoverableSpeechError(errorCode: Int): Boolean {
            return errorCode == SpeechRecognizer.ERROR_NO_MATCH ||
                errorCode == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                errorCode == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
        }

        fun mapSpeechErrorMessage(errorCode: Int, preferOffline: Boolean = false): String {
            return when (errorCode) {
                SpeechRecognizer.ERROR_NO_MATCH -> "Em chưa nghe rõ, anh nói lại giúp em nhé."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Chưa nhận được giọng nói, chạm micro hoặc mặt Lạc Lạc để nói lại nhé."
                SpeechRecognizer.ERROR_AUDIO -> "Lỗi thu âm từ micro."
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Cần kết nối mạng hoặc gói Tiếng Việt offline trong Google Speech Services."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Chưa cấp quyền Micro (RECORD_AUDIO)."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Bộ nhận diện giọng nói đang bận, hãy thử lại sau 1 giây."
                ERROR_CODE_TOO_MANY_REQUESTS -> "Dịch vụ nhận diện giọng nói đang quá tải yêu cầu, anh đợi vài giây rồi thử lại nhé."
                ERROR_CODE_SERVER_DISCONNECTED -> if (preferOffline) {
                    "Dịch vụ nhận diện giọng nói offline bị ngắt kết nối (mã 11). Hãy kiểm tra gói Tiếng Việt offline hoặc bật mạng để dùng nhận diện trực tuyến."
                } else {
                    "Kết nối tới dịch vụ nhận diện giọng nói bị ngắt (mã 11). Hãy kiểm tra mạng hoặc Google Speech Services rồi thử lại."
                }
                ERROR_CODE_LANGUAGE_NOT_SUPPORTED,
                ERROR_CODE_LANGUAGE_UNAVAILABLE -> "Thiết bị chưa tải gói nhận diện Tiếng Việt (vi-VN) hoặc dịch vụ giọng nói chưa sẵn sàng."
                ERROR_CODE_CANNOT_CHECK_SUPPORT -> "Không thể kiểm tra hỗ trợ ngôn ngữ giọng nói trên thiết bị."
                else -> "Không thể nhận diện giọng nói (mã $errorCode)."
            }
        }
    }
}
