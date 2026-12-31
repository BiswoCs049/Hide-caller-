package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CallMade
import androidx.compose.material.icons.automirrored.outlined.CallMissed
import androidx.compose.material.icons.automirrored.outlined.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CallDirection
import com.example.data.CallLog
import com.example.data.CallStatus
import com.example.data.PrivacyCrypto
import com.example.data.formatDuration
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Locale

private enum class RecentFilter(val label: String) {
    ALL("All"),
    OUTGOING("Outgoing"),
    INCOMING("Incoming"),
    MISSED("Missed"),
    FAILED("Failed"),
}

@Composable
fun RecentsScreen(
    callLogsState: UiState<List<CallLog>>,
    onRedial: (number: String, name: String?) -> Unit,
    onDeleteLog: (callId: String) -> Unit,
    onClearAll: () -> Unit,
    onBlockNumber: (number: String, label: String?) -> Unit,
    onUpdateNote: (callId: String, note: String) -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(RecentFilter.ALL) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var selectedLog by remember { mutableStateOf<CallLog?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("Recent Calls", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                Text(
                    "Encrypted call history • Owner only",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if ((callLogsState as? UiState.Success)?.data?.isNotEmpty() == true) {
                IconButton(
                    onClick = { showClearConfirm = true },
                    modifier = Modifier.testTag("clear_history_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteSweep,
                        contentDescription = "Clear call history",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search number or name") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("recents_search_input"),
        )

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RecentFilter.entries.forEach { item ->
                FilterChip(
                    selected = filter == item,
                    onClick = { filter = item },
                    label = { Text(item.label) },
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        when (callLogsState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            is UiState.Error -> {
                EmptyPlaceholderCard(
                    title = "Unable to load history",
                    subtitle = callLogsState.message,
                )
            }

            is UiState.Success -> {
                val filtered = remember(callLogsState.data, filter, searchQuery) {
                    callLogsState.data.filter { log ->
                        val matchesFilter = when (filter) {
                            RecentFilter.ALL -> true
                            RecentFilter.OUTGOING -> log.directionEnum() == CallDirection.OUTGOING
                            RecentFilter.INCOMING -> log.directionEnum() == CallDirection.INCOMING
                            RecentFilter.MISSED -> log.directionEnum() == CallDirection.MISSED || log.statusEnum() == CallStatus.MISSED
                            RecentFilter.FAILED -> log.statusEnum() == CallStatus.FAILED || log.statusEnum() == CallStatus.BLOCKED
                        }
                        val matchesQuery = searchQuery.isBlank() ||
                            log.remoteNumber.contains(searchQuery, ignoreCase = true) ||
                            (log.remoteDisplayName?.contains(searchQuery, ignoreCase = true) == true)
                        matchesFilter && matchesQuery
                    }
                }

                if (filtered.isEmpty()) {
                    EmptyPlaceholderCard(
                        title = "No private calls yet",
                        subtitle = "Outgoing and incoming virtual calls will appear here with masked caller ID details.",
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        items(filtered, key = { it.id }) { log ->
                            CallLogRow(
                                log = log,
                                onClick = { selectedLog = log },
                                onRedial = { onRedial(log.remoteNumber, log.remoteDisplayName) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear Call History?") },
            text = { Text("This permanently deletes all private call logs from your cloud account.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        onClearAll()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Clear All") }
            },
            dismissButton = { TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") } },
        )
    }

    selectedLog?.let { log ->
        var noteDraft by remember(log.id) { mutableStateOf(PrivacyCrypto.decrypt(log.encryptedNote)) }
        AlertDialog(
            onDismissRequest = { selectedLog = null },
            title = { Text(log.remoteDisplayName?.ifBlank { null } ?: log.remoteNumber) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${log.directionEnum().label} • ${log.statusEnum().label} • ${formatDuration(log.durationSeconds)}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "Caller ID: ${log.callerIdModeEnum().label}${log.virtualNumberMasked?.let { " ($it)" } ?: ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (!log.errorReason.isNullOrBlank()) {
                        Text(
                            text = log.errorReason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    OutlinedTextField(
                        value = noteDraft,
                        onValueChange = { noteDraft = it.take(400) },
                        label = { Text("Encrypted note") },
                        singleLine = false,
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            onBlockNumber(log.remoteNumber, log.remoteDisplayName)
                            selectedLog = null
                        }) {
                            Icon(Icons.Outlined.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Block")
                        }
                        TextButton(onClick = {
                            onDeleteLog(log.id)
                            selectedLog = null
                        }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(4.dp))
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateNote(log.id, noteDraft)
                    selectedLog = null
                }) { Text("Save Note") }
            },
            dismissButton = { TextButton(onClick = { selectedLog = null }) { Text("Close") } },
        )
    }
}

@Composable
private fun CallLogRow(
    log: CallLog,
    onClick: () -> Unit,
    onRedial: () -> Unit,
) {
    val dateText = remember(log.createdAt) {
        val date = log.createdAt?.toDate()
        if (date != null) SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(date) else "Just now"
    }
    val dirIcon = when {
        log.statusEnum() == CallStatus.FAILED || log.statusEnum() == CallStatus.BLOCKED -> Icons.Outlined.ErrorOutline
        log.directionEnum() == CallDirection.OUTGOING -> Icons.AutoMirrored.Outlined.CallMade
        log.directionEnum() == CallDirection.INCOMING -> Icons.AutoMirrored.Outlined.CallReceived
        else -> Icons.AutoMirrored.Outlined.CallMissed
    }
    val iconTint = when {
        log.statusEnum() == CallStatus.FAILED || log.statusEnum() == CallStatus.BLOCKED || log.directionEnum() == CallDirection.MISSED ->
            MaterialTheme.colorScheme.error
        log.directionEnum() == CallDirection.OUTGOING -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.secondary
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("call_log_row"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(dirIcon, contentDescription = log.directionEnum().label, tint = iconTint, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = log.remoteDisplayName?.ifBlank { null } ?: log.remoteNumber,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "$dateText • ${formatDuration(log.durationSeconds)}",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!log.encryptedNote.isNullOrBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Outlined.Lock,
                            contentDescription = "Has encrypted note",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
                Text(
                    text = "${log.callerIdModeEnum().shortTag} ID${log.virtualNumberMasked?.let { " • $it" } ?: ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(
                onClick = onRedial,
                modifier = Modifier.testTag("redial_log_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Call,
                    contentDescription = "Redial privately",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
fun EmptyPlaceholderCard(
    title: String,
    subtitle: String,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp)),
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(6.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
