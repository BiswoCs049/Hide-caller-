package com.example.data

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

enum class ActiveCallPhase {
    IDLE,
    CHECKING_NETWORK,
    DIALING,
    RINGING,
    INCOMING_RINGING,
    CONNECTED,
    ON_HOLD,
    ENDED,
    FAILED,
}

data class ActiveCallSession(
    val phase: ActiveCallPhase = ActiveCallPhase.IDLE,
    val remoteNumber: String = "",
    val remoteDisplayName: String? = null,
    val direction: CallDirection = CallDirection.OUTGOING,
    val callerIdMode: CallerIdMode = CallerIdMode.PRIVATE_NUMBER,
    val virtualNumber: VirtualNumber? = null,
    val routeType: CallRouteType = CallRouteType.GATEWAY_PREVIEW,
    val callSid: String? = null,
    val durationSeconds: Long = 0L,
    val muted: Boolean = false,
    val speakerOn: Boolean = false,
    val onHold: Boolean = false,
    val dtmfHistory: String = "",
    val statusDetail: String = "",
    val errorReason: String? = null,
    val persistedCallId: String? = null,
) {
    val isInCallUiVisible: Boolean
        get() = phase != ActiveCallPhase.IDLE

    val isOngoing: Boolean
        get() = phase == ActiveCallPhase.CHECKING_NETWORK ||
            phase == ActiveCallPhase.DIALING ||
            phase == ActiveCallPhase.RINGING ||
            phase == ActiveCallPhase.CONNECTED ||
            phase == ActiveCallPhase.ON_HOLD
}

class CallHardwareController(private val appContext: Context) {
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val connectivityManager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private var toneGenerator: ToneGenerator? = null

    fun hasNetworkConnection(): Boolean {
        val cm = connectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun setSpeakerphone(enabled: Boolean) {
        try {
            audioManager?.let {
                it.mode = AudioManager.MODE_IN_COMMUNICATION
                @Suppress("DEPRECATION")
                it.isSpeakerphoneOn = enabled
            }
        } catch (_: Exception) {
        }
    }

    fun setMuted(muted: Boolean) {
        try {
            audioManager?.isMicrophoneMute = muted
        } catch (_: Exception) {
        }
    }

    fun resetAudio() {
        try {
            audioManager?.let {
                it.isMicrophoneMute = false
                @Suppress("DEPRECATION")
                it.isSpeakerphoneOn = false
                it.mode = AudioManager.MODE_NORMAL
            }
        } catch (_: Exception) {
        }
    }

    fun playDtmf(digit: Char) {
        val tone = when (digit) {
            '0' -> ToneGenerator.TONE_DTMF_0
            '1' -> ToneGenerator.TONE_DTMF_1
            '2' -> ToneGenerator.TONE_DTMF_2
            '3' -> ToneGenerator.TONE_DTMF_3
            '4' -> ToneGenerator.TONE_DTMF_4
            '5' -> ToneGenerator.TONE_DTMF_5
            '6' -> ToneGenerator.TONE_DTMF_6
            '7' -> ToneGenerator.TONE_DTMF_7
            '8' -> ToneGenerator.TONE_DTMF_8
            '9' -> ToneGenerator.TONE_DTMF_9
            '*' -> ToneGenerator.TONE_DTMF_S
            '#' -> ToneGenerator.TONE_DTMF_P
            else -> return
        }
        try {
            if (toneGenerator == null) {
                toneGenerator = ToneGenerator(AudioManager.STREAM_DTMF, 55)
            }
            toneGenerator?.startTone(tone, 110)
        } catch (_: Exception) {
        }
    }

    fun release() {
        resetAudio()
        try {
            toneGenerator?.release()
            toneGenerator = null
        } catch (_: Exception) {
        }
    }
}
