package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.CallerIdMode
import com.example.data.PrivateCallRepository
import com.example.data.ThemePreference
import com.example.data.VirtualNumberStatus
import com.example.data.signOutSafely
import com.example.ui.screens.ActiveCallOverlay
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.DialerScreen
import com.example.ui.screens.RecentsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VirtualNumbersScreen
import com.example.ui.theme.PrivateCallTheme
import com.example.viewmodel.PrivateCallViewModel
import com.example.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class PrivateCallTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    KEYPAD("keypad", "Keypad", Icons.Filled.Dialpad, Icons.Outlined.Dialpad),
    RECENTS("recents", "Recents", Icons.Filled.History, Icons.Outlined.History),
    CONTACTS("contacts", "Contacts", Icons.Filled.Contacts, Icons.Outlined.Contacts),
    NUMBERS("numbers", "Numbers", Icons.Filled.SimCard, Icons.Outlined.SimCard),
    SETTINGS("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PrivateCallRoot()
        }
    }
}

@Composable
private fun PrivateCallRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        PrivateCallTheme(darkTheme = true) {
            AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
        }
    } else {
        key(user.uid) {
            val viewModel: PrivateCallViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        PrivateCallViewModel(
                            repository = PrivateCallRepository(db),
                            currentUserId = user.uid,
                            currentUserName = user.displayName ?: "Private User",
                            currentUserEmail = user.email?.trim()?.lowercase(),
                            appContext = app,
                        )
                    }
                },
            )
            AuthenticatedAppShell(
                userId = user.uid,
                userEmail = user.email?.trim()?.lowercase(),
                viewModel = viewModel,
            )
        }
    }
}

@Composable
private fun AuthenticatedAppShell(
    userId: String,
    userEmail: String?,
    viewModel: PrivateCallViewModel,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val virtualNumbersState by viewModel.virtualNumbersState.collectAsStateWithLifecycle()
    val callLogsState by viewModel.callLogsState.collectAsStateWithLifecycle()
    val blockedState by viewModel.blockedNumbersState.collectAsStateWithLifecycle()
    val contactsState by viewModel.contactsState.collectAsStateWithLifecycle()
    val dialInput by viewModel.dialInput.collectAsStateWithLifecycle()
    val callerIdOverride by viewModel.selectedCallerIdOverride.collectAsStateWithLifecycle()
    val callSession by viewModel.callSession.collectAsStateWithLifecycle()
    val accountBusy by viewModel.accountActionBusy.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val darkTheme = when (ThemePreference.fromRaw(profile?.themePreference)) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }

    val numbersList = (virtualNumbersState as? UiState.Success)?.data.orEmpty()
    val activeNumber = numbersList.firstOrNull {
        it.id == profile?.activeVirtualNumberId && it.statusEnum() == VirtualNumberStatus.ACTIVE
    } ?: numbersList.firstOrNull {
        it.defaultNumber && it.statusEnum() == VirtualNumberStatus.ACTIVE
    } ?: numbersList.firstOrNull {
        it.statusEnum() == VirtualNumberStatus.ACTIVE
    }
    val effectiveCallerId = callerIdOverride ?: CallerIdMode.fromRaw(profile?.defaultCallerIdMode)

    var selectedTab by remember { mutableStateOf(PrivateCallTab.KEYPAD) }

    BackHandler(enabled = selectedTab != PrivateCallTab.KEYPAD && !callSession.isInCallUiVisible) {
        selectedTab = PrivateCallTab.KEYPAD
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    PrivateCallTheme(darkTheme = darkTheme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useRail && !callSession.isInCallUiVisible) {
                        NavigationBar(windowInsets = WindowInsets.navigationBars) {
                            PrivateCallTab.entries.forEach { tab ->
                                val selected = tab == selectedTab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { selectedTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("nav_${tab.route}"),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useRail && !callSession.isInCallUiVisible) {
                        NavigationRail {
                            PrivateCallTab.entries.forEach { tab ->
                                val selected = tab == selectedTab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { selectedTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("rail_${tab.route}"),
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        when (selectedTab) {
                            PrivateCallTab.KEYPAD -> DialerScreen(
                                dialInput = dialInput,
                                activeNumber = activeNumber,
                                callerIdMode = effectiveCallerId,
                                contacts = (contactsState as? UiState.Success)?.data.orEmpty(),
                                onDigitPress = viewModel::appendDigit,
                                onBackspace = viewModel::backspaceDigit,
                                onClear = viewModel::clearDialInput,
                                onCallerIdChange = viewModel::setCallerIdOverride,
                                onPlaceCall = { viewModel.placeOutgoingCall() },
                                onQuickRedial = viewModel::quickRedial,
                                onOpenNumbers = { selectedTab = PrivateCallTab.NUMBERS },
                                onSimulateIncoming = { viewModel.simulateIncomingCall() },
                                onContactSelect = { contact ->
                                    viewModel.setDialInput(contact.phoneNumber)
                                },
                            )

                            PrivateCallTab.RECENTS -> RecentsScreen(
                                callLogsState = callLogsState,
                                onRedial = { number, name ->
                                    viewModel.setDialInput(number)
                                    viewModel.placeOutgoingCall(number, name)
                                },
                                onDeleteLog = viewModel::deleteCallLog,
                                onClearAll = viewModel::clearCallHistory,
                                onBlockNumber = { number, label ->
                                    viewModel.blockNumber(number, label, "Blocked from Recents")
                                },
                                onUpdateNote = viewModel::saveCallNote,
                            )

                            PrivateCallTab.CONTACTS -> ContactsScreen(
                                contactsState = contactsState,
                                onCallContact = { contact ->
                                    viewModel.setDialInput(contact.phoneNumber)
                                    viewModel.placeOutgoingCall(contact.phoneNumber, contact.name)
                                },
                                onSaveContact = viewModel::saveContact,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onDeleteContact = viewModel::deleteContact,
                                onImportDeviceContacts = viewModel::importDeviceContacts,
                                onMessage = viewModel::showMessage,
                            )

                            PrivateCallTab.NUMBERS -> VirtualNumbersScreen(
                                numbersState = virtualNumbersState,
                                activeNumberId = activeNumber?.id,
                                onProvision = viewModel::provisionVirtualNumber,
                                onSetDefault = viewModel::setDefaultVirtualNumber,
                                onTogglePaused = viewModel::toggleVirtualNumberPaused,
                                onRelease = viewModel::deleteVirtualNumber,
                            )

                            PrivateCallTab.SETTINGS -> SettingsScreen(
                                userEmail = userEmail,
                                userId = userId,
                                profile = profile,
                                blockedNumbersState = blockedState,
                                accountBusy = accountBusy,
                                onCallerIdChange = viewModel::updateDefaultCallerId,
                                onThemeChange = viewModel::updateTheme,
                                onNotificationsToggle = viewModel::updateNotificationsEnabled,
                                onAcceptCompliance = viewModel::acceptIndiaCompliance,
                                onBlockNumber = viewModel::blockNumber,
                                onUnblockNumber = viewModel::unblockNumber,
                                onClearHistory = viewModel::clearCallHistory,
                                onOpenNumbers = { selectedTab = PrivateCallTab.NUMBERS },
                                onSignOut = {
                                    signOutSafely(credentialManager, scope)
                                },
                                onDeleteAccount = {
                                    viewModel.deleteAccountAndData {
                                        signOutSafely(credentialManager, scope)
                                    }
                                },
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = callSession.isInCallUiVisible,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                ActiveCallOverlay(
                    session = callSession,
                    onToggleMute = viewModel::toggleMute,
                    onToggleSpeaker = viewModel::toggleSpeaker,
                    onToggleHold = viewModel::toggleHold,
                    onSendDtmf = viewModel::sendDtmf,
                    onEndCall = viewModel::endCall,
                    onAnswerIncoming = viewModel::answerIncomingCall,
                    onDeclineIncoming = viewModel::declineIncomingCall,
                    onDismiss = viewModel::dismissCallOverlay,
                    onSaveNote = viewModel::saveCallNote,
                )
            }
        }
    }
}
