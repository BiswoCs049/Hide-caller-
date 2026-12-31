package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.BlockedNumber
import com.example.data.CallerIdMode
import com.example.data.PrivacyCrypto
import com.example.data.TelephonyGatewayClient
import com.example.data.ThemePreference
import com.example.data.UserProfile
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.UiState

@Composable
fun SettingsScreen(
    userEmail: String?,
    userId: String,
    profile: UserProfile?,
    blockedNumbersState: UiState<List<BlockedNumber>>,
    accountBusy: Boolean,
    onCallerIdChange: (CallerIdMode) -> Unit,
    onThemeChange: (ThemePreference) -> Unit,
    onNotificationsToggle: (Boolean) -> Unit,
    onAcceptCompliance: () -> Unit,
    onBlockNumber: (phone: String, label: String?, reason: String?) -> Unit,
    onUnblockNumber: (String) -> Unit,
    onClearHistory: () -> Unit,
    onOpenNumbers: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
) {
    val context = LocalContext.current
    var showBlockedDialog by remember { mutableStateOf(false) }
    var showComplianceDialog by remember { mutableStateOf(false) }
    var showDeleteAccountConfirm by remember { mutableStateOf(false) }
    var showClearHistoryConfirm by remember { mutableStateOf(false) }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        onNotificationsToggle(granted)
    }

    val currentCallerId = CallerIdMode.fromRaw(profile?.defaultCallerIdMode)
    val currentTheme = ThemePreference.fromRaw(profile?.themePreference)
    val blockedCount = (blockedNumbersState as? UiState.Success)?.data?.size ?: 0
    val keyFingerprint = remember(userId) { PrivacyCrypto.keyFingerprint(userId) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Settings & Privacy", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
            Text(
                "Control caller ID identity, encryption, and account data",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Account Card (no personal SIM displayed!)
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(profile?.displayName ?: "Private User", style = MaterialTheme.typography.titleMedium)
                        Text(userEmail ?: "Google Authenticated", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "Key ID: $keyFingerprint",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        // Default Caller ID
        item {
            SectionCard(title = "Default Outgoing Caller ID", icon = Icons.Outlined.Shield) {
                Text(
                    "Displayed on the receiver's phone where supported by the destination telecom carrier.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CallerIdMode.entries.forEach { mode ->
                        val selected = mode == currentCallerId
                        Surface(
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onCallerIdChange(mode) }
                                .testTag("settings_caller_id_${mode.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(mode.label, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    if (selected) "Selected" else mode.shortTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Theme Preference
        item {
            SectionCard(title = "Appearance", icon = Icons.Outlined.Palette) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemePreference.entries.forEach { pref ->
                        FilterChip(
                            selected = currentTheme == pref,
                            onClick = { onThemeChange(pref) },
                            label = { Text(pref.label) },
                            modifier = Modifier.testTag("theme_chip_${pref.name.lowercase()}"),
                        )
                    }
                }
            }
        }

        // Privacy & Telecom Controls
        item {
            SectionCard(title = "Privacy & Security Controls", icon = Icons.Outlined.Lock) {
                SettingsRow(
                    icon = Icons.Outlined.SimCard,
                    title = "Virtual Number Management",
                    subtitle = "Switch, pause, or obtain regional lines",
                    onClick = onOpenNumbers,
                )
                SettingsRow(
                    icon = Icons.Outlined.Block,
                    title = "Blocked Numbers",
                    subtitle = "$blockedCount blocked numbers",
                    onClick = { showBlockedDialog = true },
                    tag = "open_blocked_button",
                )
                SettingsRow(
                    icon = Icons.Outlined.DeleteSweep,
                    title = "Clear Call History",
                    subtitle = "Delete all cloud call logs",
                    onClick = { showClearHistoryConfirm = true },
                )
                SettingsRow(
                    icon = Icons.Outlined.Policy,
                    title = "Telecom & India Compliance",
                    subtitle = if (profile?.indiaComplianceAccepted == true) "Acknowledged • TRAI/DoT notice" else "Tap to review legal disclosure",
                    onClick = { showComplianceDialog = true },
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Call Notifications", style = MaterialTheme.typography.titleSmall)
                            Text("Missed & incoming alerts", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(
                        checked = profile?.callNotificationsEnabled ?: true,
                        onCheckedChange = { enable ->
                            if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) onNotificationsToggle(true)
                                else notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onNotificationsToggle(enable)
                            }
                        },
                    )
                }
            }
        }

        // Gateway Status Card
        item {
            SectionCard(title = "Telephony Infrastructure", icon = Icons.Outlined.CloudDone) {
                Text(
                    text = if (TelephonyGatewayClient.isConfigured) {
                        "Connected to authenticated VoIP proxy (${TelephonyGatewayClient.proxyBaseUrl}). Provider keys stay strictly on the server."
                    } else {
                        "Running in Gateway Preview mode. Connect your server-side Twilio / Exotel / Plivo proxy URL via TELEPHONY_PROXY_URL in your build config to route live PSTN calls. Personal SIM numbers are never exposed."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Account Actions
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("sign_out_button"),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_sign_out))
                }

                Button(
                    onClick = { showDeleteAccountConfirm = true },
                    enabled = !accountBusy,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("delete_account_button"),
                ) {
                    if (accountBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Delete Account & All Data")
                    }
                }
            }
        }
    }

    if (showBlockedDialog) {
        BlockedNumbersDialog(
            state = blockedNumbersState,
            onBlock = onBlockNumber,
            onUnblock = onUnblockNumber,
            onDismiss = { showBlockedDialog = false },
        )
    }

    if (showComplianceDialog) {
        AlertDialog(
            onDismissRequest = { showComplianceDialog = false },
            title = { Text(stringResource(R.string.compliance_title)) },
            text = { Text(stringResource(R.string.compliance_body), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                Button(onClick = {
                    onAcceptCompliance()
                    showComplianceDialog = false
                }) { Text("I Understand") }
            },
            dismissButton = { TextButton(onClick = { showComplianceDialog = false }) { Text("Close") } },
        )
    }

    if (showClearHistoryConfirm) {
        AlertDialog(
            onDismissRequest = { showClearHistoryConfirm = false },
            title = { Text("Clear Call History?") },
            text = { Text("Permanently remove every private call record stored in your account.") },
            confirmButton = {
                Button(onClick = {
                    showClearHistoryConfirm = false
                    onClearHistory()
                }) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { showClearHistoryConfirm = false }) { Text("Cancel") } },
        )
    }

    if (showDeleteAccountConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountConfirm = false },
            title = { Text("Delete Account & Cloud Data?") },
            text = { Text("This permanently erases your virtual number settings, call history, contacts, blocked numbers, and profile.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAccountConfirm = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Delete Permanently") }
            },
            dismissButton = { TextButton(onClick = { showDeleteAccountConfirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            content()
        }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tag: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BlockedNumbersDialog(
    state: UiState<List<BlockedNumber>>,
    onBlock: (phone: String, label: String?, reason: String?) -> Unit,
    onUnblock: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var newPhone by remember { mutableStateOf("") }
    var newLabel by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Blocked Numbers") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = newPhone,
                    onValueChange = { newPhone = it.take(24) },
                    label = { Text("Number to block") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = newLabel,
                    onValueChange = { newLabel = it.take(60) },
                    label = { Text("Label (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        if (newPhone.isNotBlank()) {
                            onBlock(newPhone, newLabel.ifBlank { null }, "Manual block")
                            newPhone = ""
                            newLabel = ""
                        }
                    },
                    enabled = newPhone.length >= 3,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Block Number") }

                Spacer(Modifier.height(4.dp))
                val items = (state as? UiState.Success)?.data.orEmpty()
                if (items.isEmpty()) {
                    Text("No numbers blocked yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    items.take(8).forEach { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.label?.ifBlank { null } ?: entry.phoneNumber, style = MaterialTheme.typography.titleSmall)
                                Text(entry.phoneNumber, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onUnblock(entry.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Unblock", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
