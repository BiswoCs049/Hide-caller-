package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AvailableVirtualNumberOption
import com.example.data.VirtualNumber
import com.example.data.VirtualNumberCatalog
import com.example.data.VirtualNumberStatus
import com.example.data.countryFlagEmoji
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.UiState

@Composable
fun VirtualNumbersScreen(
    numbersState: UiState<List<VirtualNumber>>,
    activeNumberId: String?,
    onProvision: (option: AvailableVirtualNumberOption, label: String, makeDefault: Boolean) -> Unit,
    onSetDefault: (String) -> Unit,
    onTogglePaused: (VirtualNumber) -> Unit,
    onRelease: (String) -> Unit,
) {
    var showCatalog by remember { mutableStateOf(false) }
    var releaseTarget by remember { mutableStateOf<VirtualNumber?>(null) }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_privacy_shield_banner)
    } else null

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("Virtual Numbers", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                Text(
                    "Separate calling identities isolated from your personal SIM",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 7.2f)
                        .clip(RoundedCornerShape(22.dp))
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), RoundedCornerShape(22.dp)),
                ) {
                    AsyncImage(
                        model = R.drawable.img_privacy_shield_banner,
                        contentDescription = "Virtual identity banner",
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xE00B1114),
                                        Color(0x800B1114),
                                        Color.Transparent,
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(18.dp)
                            .fillMaxWidth(0.68f),
                    ) {
                        Text(
                            text = "Dedicated VoIP Lines",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color(0xFFE6F1F0),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Switch between regional numbers for work, marketplaces, and travel.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFC0D4D6),
                        )
                    }
                }
            }

            item {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Policy,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "India TRAI/DoT Compliance: Domestic +91 lines require KYC via licensed TSPs (Exotel / Plivo) and display your virtual CLI rather than hiding Caller ID. International US/UK/SG trunks support Private/No Caller ID where legally permitted.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }

            when (numbersState) {
                is UiState.Loading -> item {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                is UiState.Error -> item {
                    EmptyPlaceholderCard("Unable to load virtual numbers", numbersState.message)
                }

                is UiState.Success -> {
                    if (numbersState.data.isEmpty()) {
                        item {
                            EmptyPlaceholderCard(
                                title = "No virtual numbers yet",
                                subtitle = "Tap \"Obtain Number\" below to provision a dedicated virtual line for outgoing and incoming private calls.",
                            )
                        }
                    } else {
                        items(numbersState.data, key = { it.id }) { vn ->
                            val isActiveDefault = vn.id == activeNumberId || vn.defaultNumber
                            VirtualNumberCard(
                                vn = vn,
                                isSelected = isActiveDefault,
                                onSelect = { onSetDefault(vn.id) },
                                onTogglePause = { onTogglePaused(vn) },
                                onRelease = { releaseTarget = vn },
                            )
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { showCatalog = true },
            icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
            text = { Text("Obtain Number") },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
                .testTag("obtain_number_fab"),
        )
    }

    if (showCatalog) {
        ProvisionNumberDialog(
            onDismiss = { showCatalog = false },
            onConfirm = { option, label, makeDefault ->
                onProvision(option, label, makeDefault)
                showCatalog = false
            },
        )
    }

    releaseTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { releaseTarget = null },
            title = { Text("Release Virtual Number?") },
            text = { Text("Remove ${target.label} (${target.maskedDisplay()}) from your active lines? You can provision another anytime.") },
            confirmButton = {
                Button(onClick = {
                    onRelease(target.id)
                    releaseTarget = null
                }) { Text("Release") }
            },
            dismissButton = { TextButton(onClick = { releaseTarget = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun VirtualNumberCard(
    vn: VirtualNumber,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onTogglePause: () -> Unit,
    onRelease: () -> Unit,
) {
    val isPaused = vn.statusEnum() == VirtualNumberStatus.PAUSED
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(20.dp),
            )
            .clickable(onClick = onSelect)
            .testTag("virtual_number_card"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Text(countryFlagEmoji(vn.countryCode), style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(vn.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            vn.e164Number,
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (isSelected) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(50),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Active", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                BadgeChip(label = vn.providerEnum().displayName)
                BadgeChip(label = if (vn.supportsPrivateId) "Private CLI" else "Virtual CLI")
                if (vn.supportsInternational) {
                    BadgeChip(label = "Intl Ready")
                }
                if (isPaused) {
                    BadgeChip(label = "Paused", warn = true)
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = vn.region,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row {
                    IconButton(onClick = onTogglePause) {
                        Icon(
                            imageVector = if (isPaused) Icons.Outlined.PlayCircleOutline else Icons.Outlined.PauseCircleOutline,
                            contentDescription = if (isPaused) "Resume line" else "Pause line",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onRelease) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Release virtual number",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BadgeChip(label: String, warn: Boolean = false) {
    Surface(
        color = if (warn) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (warn) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun ProvisionNumberDialog(
    onDismiss: () -> Unit,
    onConfirm: (option: AvailableVirtualNumberOption, label: String, makeDefault: Boolean) -> Unit,
) {
    var selected by remember { mutableStateOf(VirtualNumberCatalog.options.first()) }
    var label by remember { mutableStateOf("") }
    var makeDefault by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Obtain Virtual Number") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Select a licensed regional number to keep separate from your personal SIM.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                VirtualNumberCatalog.options.forEach { option ->
                    val isPicked = selected.e164Number == option.e164Number
                    Surface(
                        color = if (isPicked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (isPicked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(14.dp),
                            )
                            .clickable { selected = option }
                            .testTag("catalog_option_${option.countryCode.lowercase()}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(countryFlagEmoji(option.countryCode), style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    option.region,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "${option.e164Number} • ${option.provider.displayName}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = if (option.supportsPrivateId) Icons.Outlined.Shield else Icons.Outlined.Public,
                                contentDescription = option.complianceTag,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(40) },
                    label = { Text("Line alias (e.g. Work, Classifieds)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("virtual_label_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Set as default outgoing line", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = makeDefault, onCheckedChange = { makeDefault = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selected, label, makeDefault) },
                modifier = Modifier.testTag("confirm_provision_button"),
            ) { Text("Activate Line") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
