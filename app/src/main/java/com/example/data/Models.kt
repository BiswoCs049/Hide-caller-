package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class CallerIdMode(val label: String, val displayPreview: String, val shortTag: String) {
    PRIVATE_NUMBER("Private Number", "Private Number", "Private"),
    NO_CALLER_ID("No Caller ID", "No Caller ID", "Hidden"),
    UNKNOWN_CALLER("Unknown Caller", "Unknown Caller", "Unknown"),
    VIRTUAL_NUMBER("Virtual Number", "Dedicated Virtual Line", "Virtual");

    companion object {
        fun fromRaw(raw: String?): CallerIdMode =
            entries.firstOrNull { it.name == raw } ?: VIRTUAL_NUMBER
    }
}

enum class ThemePreference(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System");

    companion object {
        fun fromRaw(raw: String?): ThemePreference =
            entries.firstOrNull { it.name == raw } ?: DARK
    }
}

enum class VirtualNumberProvider(
    val displayName: String,
    val regionNote: String,
    val supportsIndiaKyc: Boolean,
) {
    EXOTEL_IN("Exotel India", "TRAI/DoT Licensed TSP", true),
    PLIVO_IN("Plivo Voice", "Enterprise SIP Trunk", true),
    TWILIO_VOICE("Twilio Voice", "Global Programmable Voice", false),
    VONAGE_SIP("Vonage SIP", "Encrypted SRTP Trunking", false);

    companion object {
        fun fromRaw(raw: String?): VirtualNumberProvider =
            entries.firstOrNull { it.name == raw } ?: EXOTEL_IN
    }
}

enum class VirtualNumberStatus(val label: String) {
    ACTIVE("Active"),
    PAUSED("Paused"),
    RELEASED("Released");

    companion object {
        fun fromRaw(raw: String?): VirtualNumberStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class CallDirection(val label: String) {
    OUTGOING("Outgoing"),
    INCOMING("Incoming"),
    MISSED("Missed");

    companion object {
        fun fromRaw(raw: String?): CallDirection =
            entries.firstOrNull { it.name == raw } ?: OUTGOING
    }
}

enum class CallStatus(val label: String) {
    CONNECTED("Connected"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    MISSED("Missed"),
    CANCELLED("Cancelled"),
    BLOCKED("Blocked");

    companion object {
        fun fromRaw(raw: String?): CallStatus =
            entries.firstOrNull { it.name == raw } ?: COMPLETED
    }
}

enum class CallRouteType(val label: String) {
    VOIP_VIRTUAL("VoIP Virtual Line"),
    SIP_PRIVATE_CLI("SIP Private CLI"),
    GATEWAY_PREVIEW("Gateway Preview");

    companion object {
        fun fromRaw(raw: String?): CallRouteType =
            entries.firstOrNull { it.name == raw } ?: GATEWAY_PREVIEW
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Private User",
    val email: String? = null,
    val defaultCallerIdMode: String = CallerIdMode.VIRTUAL_NUMBER.name,
    val activeVirtualNumberId: String? = null,
    val themePreference: String = ThemePreference.DARK.name,
    val callNotificationsEnabled: Boolean = true,
    val voipEncryptionEnabled: Boolean = true,
    val indiaComplianceAccepted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class VirtualNumber(
    @DocumentId val id: String = "",
    val userId: String = "",
    val e164Number: String = "",
    val label: String = "",
    val countryCode: String = "IN",
    val region: String = "Mumbai, India",
    val provider: String = VirtualNumberProvider.EXOTEL_IN.name,
    val status: String = VirtualNumberStatus.ACTIVE.name,
    val supportsPrivateId: Boolean = false,
    val supportsInternational: Boolean = false,
    val defaultNumber: Boolean = false,
    val capabilities: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun providerEnum(): VirtualNumberProvider = VirtualNumberProvider.fromRaw(provider)
    fun statusEnum(): VirtualNumberStatus = VirtualNumberStatus.fromRaw(status)
    fun maskedDisplay(): String = maskPhoneNumber(e164Number)
}

@Keep
@IgnoreExtraProperties
data class CallLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val remoteNumber: String = "",
    val remoteDisplayName: String? = null,
    val direction: String = CallDirection.OUTGOING.name,
    val callerIdMode: String = CallerIdMode.VIRTUAL_NUMBER.name,
    val virtualNumberId: String? = null,
    val virtualNumberMasked: String? = null,
    val durationSeconds: Long = 0L,
    val status: String = CallStatus.COMPLETED.name,
    val routeType: String = CallRouteType.GATEWAY_PREVIEW.name,
    val errorReason: String? = null,
    val encryptedNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun directionEnum(): CallDirection = CallDirection.fromRaw(direction)
    fun callerIdModeEnum(): CallerIdMode = CallerIdMode.fromRaw(callerIdMode)
    fun statusEnum(): CallStatus = CallStatus.fromRaw(status)
    fun routeTypeEnum(): CallRouteType = CallRouteType.fromRaw(routeType)
}

@Keep
@IgnoreExtraProperties
data class BlockedNumber(
    @DocumentId val id: String = "",
    val userId: String = "",
    val phoneNumber: String = "",
    val label: String? = null,
    val reason: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PrivateContact(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val phoneNumber: String = "",
    val encryptedNote: String? = null,
    val favorite: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class AvailableVirtualNumberOption(
    val e164Number: String,
    val countryCode: String,
    val region: String,
    val provider: VirtualNumberProvider,
    val supportsPrivateId: Boolean,
    val supportsInternational: Boolean,
    val capabilities: List<String>,
    val complianceTag: String,
)

object VirtualNumberCatalog {
    val options: List<AvailableVirtualNumberOption> = listOf(
        AvailableVirtualNumberOption(
            e164Number = "+912250914410",
            countryCode = "IN",
            region = "Mumbai, India",
            provider = VirtualNumberProvider.EXOTEL_IN,
            supportsPrivateId = false,
            supportsInternational = false,
            capabilities = listOf("voice_out", "voice_in", "masked_virtual_cli"),
            complianceTag = "TRAI KYC Ready",
        ),
        AvailableVirtualNumberOption(
            e164Number = "+918061982204",
            countryCode = "IN",
            region = "Bengaluru, India",
            provider = VirtualNumberProvider.PLIVO_IN,
            supportsPrivateId = false,
            supportsInternational = false,
            capabilities = listOf("voice_out", "voice_in", "dtmf"),
            complianceTag = "TRAI KYC Ready",
        ),
        AvailableVirtualNumberOption(
            e164Number = "+911140893317",
            countryCode = "IN",
            region = "New Delhi, India",
            provider = VirtualNumberProvider.EXOTEL_IN,
            supportsPrivateId = false,
            supportsInternational = false,
            capabilities = listOf("voice_out", "voice_in", "masked_virtual_cli"),
            complianceTag = "TRAI KYC Ready",
        ),
        AvailableVirtualNumberOption(
            e164Number = "+14155550192",
            countryCode = "US",
            region = "San Francisco, US",
            provider = VirtualNumberProvider.TWILIO_VOICE,
            supportsPrivateId = true,
            supportsInternational = true,
            capabilities = listOf("voice_out", "voice_in", "private_cli", "intl"),
            complianceTag = "STIR/SHAKEN Verified",
        ),
        AvailableVirtualNumberOption(
            e164Number = "+442079460821",
            countryCode = "GB",
            region = "London, UK",
            provider = VirtualNumberProvider.VONAGE_SIP,
            supportsPrivateId = true,
            supportsInternational = true,
            capabilities = listOf("voice_out", "voice_in", "private_cli", "intl"),
            complianceTag = "Ofcom SIP Compliant",
        ),
        AvailableVirtualNumberOption(
            e164Number = "+6531584429",
            countryCode = "SG",
            region = "Singapore",
            provider = VirtualNumberProvider.TWILIO_VOICE,
            supportsPrivateId = true,
            supportsInternational = true,
            capabilities = listOf("voice_out", "voice_in", "private_cli", "intl"),
            complianceTag = "IMDA Verified Trunk",
        ),
    )
}

fun maskPhoneNumber(raw: String): String {
    val clean = raw.trim()
    if (clean.length <= 4) return "••••"
    val prefix = if (clean.startsWith("+")) clean.take(3) else ""
    val suffix = clean.takeLast(4)
    return if (prefix.isNotEmpty()) "$prefix •••• ••$suffix" else "•••• $suffix"
}

fun formatDuration(seconds: Long): String {
    val s = seconds.coerceAtLeast(0L)
    val hrs = s / 3600
    val mins = (s % 3600) / 60
    val secs = s % 60
    return if (hrs > 0) {
        "%d:%02d:%02d".format(hrs, mins, secs)
    } else {
        "%02d:%02d".format(mins, secs)
    }
}

fun normalizeDialNumber(raw: String): String =
    raw.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }.take(24)

fun isValidDialableNumber(raw: String): Boolean {
    val normalized = normalizeDialNumber(raw)
    val digitCount = normalized.count { it.isDigit() }
    return digitCount >= 3 && normalized.length <= 24 && Regex("^\\+?[0-9*#]+$").matches(normalized)
}

fun countryFlagEmoji(countryCode: String): String = when (countryCode.uppercase()) {
    "IN" -> "🇮🇳"
    "US" -> "🇺🇸"
    "GB" -> "🇬🇧"
    "SG" -> "🇸🇬"
    "DE" -> "🇩🇪"
    else -> "🌐"
}
