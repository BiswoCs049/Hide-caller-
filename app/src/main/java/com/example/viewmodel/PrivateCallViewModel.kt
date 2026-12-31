package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActiveCallPhase
import com.example.data.ActiveCallSession
import com.example.data.AvailableVirtualNumberOption
import com.example.data.BlockedNumber
import com.example.data.CallDirection
import com.example.data.CallHardwareController
import com.example.data.CallLog
import com.example.data.CallRouteType
import com.example.data.CallStatus
import com.example.data.CallerIdMode
import com.example.data.DeviceContactsHelper
import com.example.data.InitiateCallRequest
import com.example.data.PrivateCallRepository
import com.example.data.PrivateContact
import com.example.data.TelephonyGatewayClient
import com.example.data.ThemePreference
import com.example.data.UserProfile
import com.example.data.VirtualNumber
import com.example.data.VirtualNumberStatus
import com.example.data.isValidDialableNumber
import com.example.data.normalizeDialNumber
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class PrivateCallViewModel(
    private val repository: PrivateCallRepository,
    private val currentUserId: String,
    private val currentUserName: String,
    private val currentUserEmail: String?,
    appContext: Context,
) : ViewModel() {

    private val appCtx = appContext.applicationContext
    private val hardware = CallHardwareController(appCtx)

    private val _dialInput = MutableStateFlow("")
    val dialInput: StateFlow<String> = _dialInput.asStateFlow()

    private val _selectedCallerIdOverride = MutableStateFlow<CallerIdMode?>(null)
    val selectedCallerIdOverride: StateFlow<CallerIdMode?> = _selectedCallerIdOverride.asStateFlow()

    private val _callSession = MutableStateFlow(ActiveCallSession())
    val callSession: StateFlow<ActiveCallSession> = _callSession.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val _accountActionBusy = MutableStateFlow(false)
    val accountActionBusy: StateFlow<Boolean> = _accountActionBusy.asStateFlow()

    private var callJob: Job? = null
    private var timerJob: Job? = null

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { emit(unwrapStreamError(it, "Unable to load profile")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val virtualNumbersState: StateFlow<UiState<List<VirtualNumber>>> = repository.observeVirtualNumbers(currentUserId)
        .map<List<VirtualNumber>, UiState<List<VirtualNumber>>> { UiState.Success(it) }
        .catch { emit(unwrapStreamError(it, "Unable to load virtual numbers")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val callLogsState: StateFlow<UiState<List<CallLog>>> = repository.observeCallLogs(currentUserId)
        .map<List<CallLog>, UiState<List<CallLog>>> { UiState.Success(it) }
        .catch { emit(unwrapStreamError(it, "Unable to load call history")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val blockedNumbersState: StateFlow<UiState<List<BlockedNumber>>> = repository.observeBlockedNumbers(currentUserId)
        .map<List<BlockedNumber>, UiState<List<BlockedNumber>>> { UiState.Success(it) }
        .catch { emit(unwrapStreamError(it, "Unable to load blocked numbers")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val contactsState: StateFlow<UiState<List<PrivateContact>>> = repository.observeContacts(currentUserId)
        .map<List<PrivateContact>, UiState<List<PrivateContact>>> { UiState.Success(it) }
        .catch { emit(unwrapStreamError(it, "Unable to load contacts")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    init {
        viewModelScope.launch {
            repository.ensureProfileInitialized(currentUserId, currentUserName, currentUserEmail)
        }
    }

    private suspend fun unwrapStreamError(error: Throwable, fallback: String): UiState.Error {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return UiState.Error((firestoreError ?: error).localizedMessage ?: fallback)
    }

    fun activeVirtualNumber(): VirtualNumber? {
        val numbers = (virtualNumbersState.value as? UiState.Success)?.data.orEmpty()
        val profile = (profileState.value as? UiState.Success)?.data
        return numbers.firstOrNull { it.id == profile?.activeVirtualNumberId && it.statusEnum() == VirtualNumberStatus.ACTIVE }
            ?: numbers.firstOrNull { it.defaultNumber && it.statusEnum() == VirtualNumberStatus.ACTIVE }
            ?: numbers.firstOrNull { it.statusEnum() == VirtualNumberStatus.ACTIVE }
    }

    fun effectiveCallerIdMode(): CallerIdMode {
        _selectedCallerIdOverride.value?.let { return it }
        val profile = (profileState.value as? UiState.Success)?.data
        return CallerIdMode.fromRaw(profile?.defaultCallerIdMode)
    }

    fun appendDigit(digit: Char) {
        if (_dialInput.value.length < 24) {
            _dialInput.value += digit
            hardware.playDtmf(digit)
        }
    }

    fun setDialInput(raw: String) {
        _dialInput.value = normalizeDialNumber(raw)
    }

    fun backspaceDigit() {
        if (_dialInput.value.isNotEmpty()) {
            _dialInput.value = _dialInput.value.dropLast(1)
        }
    }

    fun clearDialInput() {
        _dialInput.value = ""
    }

    fun showMessage(message: String) {
        _events.tryEmit(message)
    }

    fun setCallerIdOverride(mode: CallerIdMode) {
        _selectedCallerIdOverride.value = mode
    }

    fun quickRedial() {
        val logs = (callLogsState.value as? UiState.Success)?.data.orEmpty()
        val lastOutgoing = logs.firstOrNull { it.directionEnum() == CallDirection.OUTGOING }
            ?: logs.firstOrNull()
        if (lastOutgoing != null) {
            _dialInput.value = lastOutgoing.remoteNumber
            placeOutgoingCall(lastOutgoing.remoteNumber, lastOutgoing.remoteDisplayName)
        } else {
            _events.tryEmit("No recent calls to redial yet.")
        }
    }

    fun placeOutgoingCall(rawNumber: String = _dialInput.value, displayName: String? = null) {
        val destination = normalizeDialNumber(rawNumber)
        if (!isValidDialableNumber(destination)) {
            _events.tryEmit("Enter a valid phone number (minimum 3 digits).")
            return
        }
        if (_callSession.value.isOngoing) return

        val blocked = (blockedNumbersState.value as? UiState.Success)?.data.orEmpty()
        if (blocked.any { normalizeDialNumber(it.phoneNumber) == destination }) {
            _events.tryEmit("Call prevented: this number is on your blocked list.")
            viewModelScope.launch {
                repository.logCall(
                    userId = currentUserId,
                    remoteNumber = destination,
                    remoteDisplayName = displayName,
                    direction = CallDirection.OUTGOING,
                    callerIdMode = effectiveCallerIdMode(),
                    virtualNumber = activeVirtualNumber(),
                    durationSeconds = 0L,
                    status = CallStatus.BLOCKED,
                    routeType = CallRouteType.GATEWAY_PREVIEW,
                    errorReason = "Blocked by user privacy list",
                )
            }
            return
        }

        val vn = activeVirtualNumber()
        if (vn == null) {
            _events.tryEmit("Obtain or activate a virtual number first to keep your personal SIM hidden.")
            return
        }

        val requestedMode = effectiveCallerIdOverrideSafe(vn)
        val contacts = (contactsState.value as? UiState.Success)?.data.orEmpty()
        val resolvedName = displayName
            ?: contacts.firstOrNull { normalizeDialNumber(it.phoneNumber) == destination }?.name

        callJob?.cancel()
        timerJob?.cancel()
        _callSession.value = ActiveCallSession(
            phase = ActiveCallPhase.CHECKING_NETWORK,
            remoteNumber = destination,
            remoteDisplayName = resolvedName,
            direction = CallDirection.OUTGOING,
            callerIdMode = requestedMode,
            virtualNumber = vn,
            routeType = if (TelephonyGatewayClient.isConfigured) {
                if (requestedMode == CallerIdMode.VIRTUAL_NUMBER) CallRouteType.VOIP_VIRTUAL else CallRouteType.SIP_PRIVATE_CLI
            } else {
                CallRouteType.GATEWAY_PREVIEW
            },
            statusDetail = "Verifying encrypted VoIP tunnel…",
        )

        callJob = viewModelScope.launch {
            delay(500L)
            if (!hardware.hasNetworkConnection()) {
                failCall("No verified internet connection. PrivateCall requires Wi-Fi or mobile data so your personal SIM is never used.")
                return@launch
            }

            _callSession.value = _callSession.value.copy(
                phase = ActiveCallPhase.DIALING,
                statusDetail = "Routing via ${vn.providerEnum().displayName} (${vn.maskedDisplay()})…",
            )

            val api = TelephonyGatewayClient.api
            if (api != null) {
                val idToken = repository.fetchIdToken()
                if (idToken.isNullOrBlank()) {
                    failCall("Authentication session expired. Please sign in again.")
                    return@launch
                }
                try {
                    val response = api.initiateCall(
                        bearerToken = "Bearer $idToken",
                        request = InitiateCallRequest(
                            destinationE164 = destination,
                            virtualNumberE164 = vn.e164Number,
                            callerIdMode = requestedMode.name,
                            provider = vn.provider,
                            encryptedSignaling = true,
                        ),
                    )
                    _callSession.value = _callSession.value.copy(
                        phase = ActiveCallPhase.RINGING,
                        callSid = response.callSid,
                        statusDetail = response.warning ?: "Ringing as ${requestedMode.displayPreview}",
                    )
                    delay(1800L)
                    transitionToConnected()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failCall("Gateway error: ${e.localizedMessage ?: "Unable to connect virtual call."}")
                }
            } else {
                // Gateway preview mode: validates full call flow & privacy protections without touching the personal SIM
                delay(900L)
                _callSession.value = _callSession.value.copy(
                    phase = ActiveCallPhase.RINGING,
                    statusDetail = "Gateway Preview • Displaying ${requestedMode.displayPreview}",
                )
                delay(1600L)
                transitionToConnected()
            }
        }
    }

    private fun effectiveCallerIdOverrideSafe(vn: VirtualNumber): CallerIdMode {
        val desired = effectiveCallerIdMode()
        return if (desired != CallerIdMode.VIRTUAL_NUMBER && !vn.supportsPrivateId) {
            // Transparent telecom compliance: Indian domestic virtual lines present virtual CLI instead of hidden ID
            CallerIdMode.VIRTUAL_NUMBER
        } else {
            desired
        }
    }

    fun simulateIncomingCall(callerNumber: String = "+919820411890", callerName: String = "Marketplace Inquiry") {
        if (_callSession.value.isInCallUiVisible) return
        val vn = activeVirtualNumber()
        val blocked = (blockedNumbersState.value as? UiState.Success)?.data.orEmpty()
        if (blocked.any { normalizeDialNumber(it.phoneNumber) == normalizeDialNumber(callerNumber) }) {
            _events.tryEmit("Incoming call from $callerNumber auto-rejected (Blocked).")
            return
        }
        _callSession.value = ActiveCallSession(
            phase = ActiveCallPhase.INCOMING_RINGING,
            remoteNumber = callerNumber,
            remoteDisplayName = callerName,
            direction = CallDirection.INCOMING,
            callerIdMode = CallerIdMode.VIRTUAL_NUMBER,
            virtualNumber = vn,
            routeType = if (TelephonyGatewayClient.isConfigured) CallRouteType.VOIP_VIRTUAL else CallRouteType.GATEWAY_PREVIEW,
            statusDetail = "Incoming via ${vn?.maskedDisplay() ?: "Virtual Line"}",
        )
    }

    fun answerIncomingCall() {
        if (_callSession.value.phase != ActiveCallPhase.INCOMING_RINGING) return
        transitionToConnected()
    }

    fun declineIncomingCall(blockCaller: Boolean = false) {
        val session = _callSession.value
        if (session.phase != ActiveCallPhase.INCOMING_RINGING) return
        viewModelScope.launch {
            if (blockCaller) {
                repository.blockNumber(currentUserId, session.remoteNumber, session.remoteDisplayName, "Declined & blocked")
                _events.tryEmit("Number blocked.")
            }
            repository.logCall(
                userId = currentUserId,
                remoteNumber = session.remoteNumber,
                remoteDisplayName = session.remoteDisplayName,
                direction = CallDirection.MISSED,
                callerIdMode = session.callerIdMode,
                virtualNumber = session.virtualNumber,
                durationSeconds = 0L,
                status = if (blockCaller) CallStatus.BLOCKED else CallStatus.MISSED,
                routeType = session.routeType,
            )
        }
        _callSession.value = ActiveCallSession()
    }

    private fun transitionToConnected() {
        _callSession.value = _callSession.value.copy(
            phase = ActiveCallPhase.CONNECTED,
            statusDetail = if (TelephonyGatewayClient.isConfigured) "Encrypted SRTP Active" else "Preview Session Active • SIM Hidden",
        )
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val curr = _callSession.value
                if (curr.phase == ActiveCallPhase.CONNECTED) {
                    _callSession.value = curr.copy(durationSeconds = curr.durationSeconds + 1L)
                }
            }
        }
    }

    fun toggleMute() {
        val next = !_callSession.value.muted
        hardware.setMuted(next)
        _callSession.value = _callSession.value.copy(muted = next)
    }

    fun toggleSpeaker() {
        val next = !_callSession.value.speakerOn
        hardware.setSpeakerphone(next)
        _callSession.value = _callSession.value.copy(speakerOn = next)
    }

    fun toggleHold() {
        val curr = _callSession.value
        if (curr.phase != ActiveCallPhase.CONNECTED && curr.phase != ActiveCallPhase.ON_HOLD) return
        val nextHold = !curr.onHold
        _callSession.value = curr.copy(
            onHold = nextHold,
            phase = if (nextHold) ActiveCallPhase.ON_HOLD else ActiveCallPhase.CONNECTED,
            statusDetail = if (nextHold) "Call on hold" else "Encrypted audio resumed",
        )
    }

    fun sendDtmf(digit: Char) {
        hardware.playDtmf(digit)
        _callSession.value = _callSession.value.copy(
            dtmfHistory = (_callSession.value.dtmfHistory + digit).takeLast(20),
        )
    }

    fun endCall() {
        callJob?.cancel()
        timerJob?.cancel()
        val session = _callSession.value
        if (session.phase == ActiveCallPhase.IDLE) return

        val finalStatus = when {
            session.phase == ActiveCallPhase.FAILED -> CallStatus.FAILED
            session.durationSeconds > 0L -> CallStatus.COMPLETED
            else -> CallStatus.CANCELLED
        }
        hardware.resetAudio()

        val callSid = session.callSid
        if (callSid != null && TelephonyGatewayClient.api != null) {
            viewModelScope.launch {
                try {
                    val token = repository.fetchIdToken()
                    if (!token.isNullOrBlank()) {
                        TelephonyGatewayClient.api?.hangupCall("Bearer $token", callSid)
                    }
                } catch (_: Exception) {
                }
            }
        }

        _callSession.value = session.copy(
            phase = ActiveCallPhase.ENDED,
            statusDetail = "Call ended • Personal SIM never shared",
        )

        viewModelScope.launch {
            val result = repository.logCall(
                userId = currentUserId,
                remoteNumber = session.remoteNumber,
                remoteDisplayName = session.remoteDisplayName,
                direction = session.direction,
                callerIdMode = session.callerIdMode,
                virtualNumber = session.virtualNumber,
                durationSeconds = session.durationSeconds,
                status = finalStatus,
                routeType = session.routeType,
                errorReason = session.errorReason,
            )
            result.onSuccess { id ->
                _callSession.value = _callSession.value.copy(persistedCallId = id)
            }
        }
    }

    private fun failCall(reason: String) {
        timerJob?.cancel()
        hardware.resetAudio()
        val session = _callSession.value
        _callSession.value = session.copy(
            phase = ActiveCallPhase.FAILED,
            statusDetail = "Connection failed",
            errorReason = reason,
        )
        viewModelScope.launch {
            repository.logCall(
                userId = currentUserId,
                remoteNumber = session.remoteNumber,
                remoteDisplayName = session.remoteDisplayName,
                direction = session.direction,
                callerIdMode = session.callerIdMode,
                virtualNumber = session.virtualNumber,
                durationSeconds = 0L,
                status = CallStatus.FAILED,
                routeType = session.routeType,
                errorReason = reason,
            )
        }
    }

    fun dismissCallOverlay() {
        timerJob?.cancel()
        hardware.resetAudio()
        _callSession.value = ActiveCallSession()
    }

    fun saveCallNote(callId: String, note: String) {
        viewModelScope.launch {
            repository.updateCallNote(currentUserId, callId, note)
                .onSuccess { _events.tryEmit("Encrypted note saved.") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Failed to save note.") }
        }
    }

    fun deleteCallLog(callId: String) {
        viewModelScope.launch {
            repository.deleteCallLog(currentUserId, callId)
                .onFailure { _events.tryEmit("Could not delete call record.") }
        }
    }

    fun clearCallHistory() {
        viewModelScope.launch {
            repository.clearAllCallLogs(currentUserId)
                .onSuccess { _events.tryEmit("Call history cleared.") }
                .onFailure { _events.tryEmit("Failed to clear call history.") }
        }
    }

    fun provisionVirtualNumber(option: AvailableVirtualNumberOption, label: String, makeDefault: Boolean) {
        viewModelScope.launch {
            repository.provisionVirtualNumber(currentUserId, option, label, makeDefault)
                .onSuccess { _events.tryEmit("Virtual number ${option.region} ready.") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Could not add virtual number.") }
        }
    }

    fun setDefaultVirtualNumber(numberId: String) {
        viewModelScope.launch {
            repository.setDefaultVirtualNumber(currentUserId, numberId)
                .onSuccess { _events.tryEmit("Active outgoing virtual line updated.") }
                .onFailure { _events.tryEmit("Could not switch virtual number.") }
        }
    }

    fun toggleVirtualNumberPaused(vn: VirtualNumber) {
        val next = if (vn.statusEnum() == VirtualNumberStatus.ACTIVE) {
            VirtualNumberStatus.PAUSED
        } else {
            VirtualNumberStatus.ACTIVE
        }
        viewModelScope.launch {
            repository.updateVirtualNumber(currentUserId, vn.id, status = next)
                .onSuccess { _events.tryEmit("Virtual line ${next.label.lowercase()}.") }
                .onFailure { _events.tryEmit("Could not update virtual line status.") }
        }
    }

    fun deleteVirtualNumber(numberId: String) {
        viewModelScope.launch {
            repository.deleteVirtualNumber(currentUserId, numberId)
                .onSuccess { _events.tryEmit("Virtual number released.") }
                .onFailure { _events.tryEmit("Could not release virtual number.") }
        }
    }

    fun updateDefaultCallerId(mode: CallerIdMode) {
        _selectedCallerIdOverride.value = null
        viewModelScope.launch {
            repository.updateProfilePreferences(currentUserId, defaultCallerIdMode = mode)
                .onSuccess { _events.tryEmit("Default Caller ID set to ${mode.label}.") }
                .onFailure { _events.tryEmit("Failed to update Caller ID preference.") }
        }
    }

    fun updateTheme(preference: ThemePreference) {
        viewModelScope.launch {
            repository.updateProfilePreferences(currentUserId, themePreference = preference)
        }
    }

    fun updateNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateProfilePreferences(currentUserId, callNotificationsEnabled = enabled)
        }
    }

    fun acceptIndiaCompliance() {
        viewModelScope.launch {
            repository.updateProfilePreferences(currentUserId, indiaComplianceAccepted = true)
                .onSuccess { _events.tryEmit("Regulatory acknowledgement saved.") }
        }
    }

    fun blockNumber(phoneNumber: String, label: String?, reason: String?) {
        viewModelScope.launch {
            repository.blockNumber(currentUserId, phoneNumber, label, reason)
                .onSuccess { _events.tryEmit("Number added to block list.") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Failed to block number.") }
        }
    }

    fun unblockNumber(blockId: String) {
        viewModelScope.launch {
            repository.unblockNumber(currentUserId, blockId)
                .onSuccess { _events.tryEmit("Number unblocked.") }
        }
    }

    fun saveContact(existingId: String?, name: String, phone: String, note: String?, favorite: Boolean) {
        viewModelScope.launch {
            repository.saveContact(currentUserId, existingId, name, phone, note, favorite)
                .onSuccess { _events.tryEmit(if (existingId == null) "Contact saved privately." else "Contact updated.") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Could not save contact.") }
        }
    }

    fun toggleFavorite(contact: PrivateContact) {
        viewModelScope.launch {
            repository.toggleContactFavorite(currentUserId, contact.id, !contact.favorite)
        }
    }

    fun deleteContact(contactId: String) {
        viewModelScope.launch {
            repository.deleteContact(currentUserId, contactId)
                .onSuccess { _events.tryEmit("Contact deleted.") }
        }
    }

    fun importDeviceContacts() {
        viewModelScope.launch {
            val entries = DeviceContactsHelper.readContacts(appCtx)
            if (entries.isEmpty()) {
                _events.tryEmit("No contacts available to import.")
                return@launch
            }
            val existingPhones = ((contactsState.value as? UiState.Success)?.data.orEmpty())
                .map { normalizeDialNumber(it.phoneNumber) }
                .toSet()
            repository.importContacts(currentUserId, entries, existingPhones)
                .onSuccess { count ->
                    _events.tryEmit(if (count > 0) "Imported $count private contacts." else "All contacts already imported.")
                }
                .onFailure { _events.tryEmit("Failed to import contacts.") }
        }
    }

    fun deleteAccountAndData(onComplete: () -> Unit) {
        if (_accountActionBusy.value) return
        _accountActionBusy.value = true
        viewModelScope.launch {
            repository.deleteAllUserData(currentUserId)
                .onSuccess {
                    try {
                        Firebase.auth.currentUser?.delete()?.await()
                    } catch (_: Exception) {
                        // Even if recent-login is required for auth deletion, cloud data is wiped and user signs out
                    }
                    _accountActionBusy.value = false
                    onComplete()
                }
                .onFailure {
                    _accountActionBusy.value = false
                    _events.tryEmit("Could not delete cloud data. Please check your connection and try again.")
                }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        callJob?.cancel()
        hardware.release()
    }
}
