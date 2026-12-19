package com.myrouter.app.ui.devices

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.myrouter.app.R
import com.myrouter.app.data.model.DeviceIconKind
import com.myrouter.app.data.model.RouterDevice
import com.myrouter.app.data.model.SortOption
import com.myrouter.app.ui.components.RenameDeviceDialog
import com.myrouter.app.ui.theme.AllowedGreen
import com.myrouter.app.ui.theme.BlockedRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesScreen(
    viewModel: DevicesViewModel,
    onOpenSettings: () -> Unit,
    onOpenLearnMode: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val unknownFallback = stringResource(R.string.unknown_device)

    var selectedTab by remember { mutableIntStateOf(0) }
    var deviceToBlock by remember { mutableStateOf<RouterDevice?>(null) }
    var deviceToUnblock by remember { mutableStateOf<RouterDevice?>(null) }
    var deviceToRename by remember { mutableStateOf<RouterDevice?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.startAutoRefresh()
                Lifecycle.Event.ON_PAUSE -> viewModel.stopAutoRefresh()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            if (event is DevicesEvent.ShowMessage) {
                val msg = if (event.arg != null) {
                    context.getString(event.messageResId, event.arg)
                } else {
                    context.getString(event.messageResId)
                }
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    val activeList = remember(state, selectedTab, unknownFallback) {
        val base = if (selectedTab == 0) state.onlineDevices else state.blockedDevices
        val q = state.searchQuery.trim().lowercase()
        val filtered = if (q.isEmpty()) base else base.filter { d ->
            d.displayName(unknownFallback).lowercase().contains(q) ||
                d.ip.lowercase().contains(q) ||
                d.mac.lowercase().contains(q)
        }
        when (state.sortOption) {
            SortOption.NAME -> filtered.sortedBy { it.displayName(unknownFallback).lowercase() }
            SortOption.SIGNAL -> filtered.sortedByDescending { it.rssi ?: -999 }
            SortOption.NEWEST -> filtered.sortedByDescending { it.firstSeenEpochMs }
        }
    }

    deviceToBlock?.let { target ->
        val name = target.displayName(unknownFallback)
        AlertDialog(
            onDismissRequest = { deviceToBlock = null },
            title = { Text(stringResource(R.string.confirm_block_title)) },
            text = { Text(stringResource(R.string.confirm_block_message, name)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.blockDevice(target, name)
                        deviceToBlock = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BlockedRed)
                ) {
                    Text(stringResource(R.string.action_block))
                }
            },
            dismissButton = {
                TextButton(onClick = { deviceToBlock = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    deviceToUnblock?.let { target ->
        val name = target.displayName(unknownFallback)
        AlertDialog(
            onDismissRequest = { deviceToUnblock = null },
            title = { Text(stringResource(R.string.confirm_unblock_title)) },
            text = { Text(stringResource(R.string.confirm_unblock_message, name)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.unblockDevice(target, name)
                        deviceToUnblock = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AllowedGreen)
                ) {
                    Text(stringResource(R.string.action_unblock))
                }
            },
            dismissButton = {
                TextButton(onClick = { deviceToUnblock = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    deviceToRename?.let { target ->
        RenameDeviceDialog(
            initialNickname = target.nickname.orEmpty(),
            deviceHostName = target.hostName,
            onSave = { nick ->
                viewModel.renameDevice(target.mac, nick)
                deviceToRename = null
            },
            onDismiss = { deviceToRename = null }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = viewModel::refresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.refresh))
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.settings_title))
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Router,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.routerModel,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${if (state.isConnected) stringResource(R.string.status_connected) else stringResource(R.string.status_reconnecting)} · ${stringResource(R.string.devices_online_count, state.onlineDevices.size)} · ${stringResource(R.string.last_updated, state.lastUpdatedText)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (state.isWhitelistWarning) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                                Icon(
                                    Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.err_whitelist_mode),
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }

                if (state.isMethodsMissing) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = stringResource(R.string.err_methods_missing),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(Modifier.height(8.dp))
                                Button(onClick = onOpenLearnMode) {
                                    Text(stringResource(R.string.settings_learn_mode))
                                }
                            }
                        }
                    }
                }

                item {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                        ) {
                            Text("${stringResource(R.string.tab_online)} (${state.onlineDevices.size})")
                        }
                        SegmentedButton(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                        ) {
                            Text("${stringResource(R.string.tab_blocked)} (${state.blockedDevices.size})")
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::onSearchChange,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        placeholder = { Text(stringResource(R.string.search_devices)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.sortOption == SortOption.NAME,
                            onClick = { viewModel.onSortChange(SortOption.NAME) },
                            label = { Text(stringResource(R.string.sort_name)) }
                        )
                        FilterChip(
                            selected = state.sortOption == SortOption.SIGNAL,
                            onClick = { viewModel.onSortChange(SortOption.SIGNAL) },
                            label = { Text(stringResource(R.string.sort_signal)) }
                        )
                        FilterChip(
                            selected = state.sortOption == SortOption.NEWEST,
                            onClick = { viewModel.onSortChange(SortOption.NEWEST) },
                            label = { Text(stringResource(R.string.sort_newest)) }
                        )
                    }
                }

                if (activeList.isEmpty()) {
                    item {
                        Text(
                            text = if (selectedTab == 0) {
                                stringResource(R.string.empty_online)
                            } else {
                                stringResource(R.string.empty_blocked)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 28.dp, horizontal = 8.dp)
                        )
                    }
                } else {
                    items(activeList, key = { "${selectedTab}_${it.mac}" }) { device ->
                        DeviceCard(
                            device = device,
                            displayName = device.displayName(unknownFallback),
                            isWhitelistLocked = state.isWhitelistWarning,
                            onToggleBlock = {
                                if (device.isBlocked) deviceToUnblock = device else deviceToBlock = device
                            },
                            onRename = { deviceToRename = device }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DeviceCard(
    device: RouterDevice,
    displayName: String,
    isWhitelistLocked: Boolean,
    onToggleBlock: () -> Unit,
    onRename: () -> Unit
) {
    val icon = when (device.iconKind) {
        DeviceIconKind.PHONE -> Icons.Rounded.Smartphone
        DeviceIconKind.LAPTOP -> Icons.Rounded.Laptop
        DeviceIconKind.TV -> Icons.Rounded.Tv
        DeviceIconKind.UNKNOWN -> Icons.Rounded.DevicesOther
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = {}, onLongClick = onRename)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (device.isThisPhone) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "· ${stringResource(R.string.this_phone)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else if (device.isNew) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "· ${stringResource(R.string.badge_new)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AllowedGreen
                            )
                        }
                    }
                    Text(
                        text = "${device.ip} · ${device.band}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = device.mac,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onRename) {
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.rename_device),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Wifi,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = device.rssi?.let { "$it dBm" } ?: "—",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = onToggleBlock,
                    enabled = !device.isThisPhone && !isWhitelistLocked,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (device.isBlocked) BlockedRed else AllowedGreen,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = if (device.isBlocked) Icons.Rounded.Block else Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (device.isBlocked) {
                            stringResource(R.string.action_unblock)
                        } else {
                            stringResource(R.string.action_allowed)
                        }
                    )
                }
            }
        }
    }
}
