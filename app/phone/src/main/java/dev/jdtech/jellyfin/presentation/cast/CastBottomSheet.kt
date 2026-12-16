package dev.jdtech.jellyfin.presentation.cast

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.player.cast.models.CastConnectionState
import dev.jdtech.jellyfin.player.cast.models.Device
import dev.jdtech.jellyfin.player.cast.models.DeviceSource
import dev.jdtech.jellyfin.player.cast.presentation.CastPlayerViewModel
import dev.jdtech.jellyfin.presentation.cast.components.CastDeviceItem
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.presentation.utils.rememberBottomSheetSafePadding

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CastBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
    viewModel: CastPlayerViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val devices = uiState.availableDevices
    val connectedDevice = uiState.connectedDevice
    val connectionState = uiState.connectionState

    DisposableEffect(viewModel.sessionManager) {
        viewModel.sessionManager.setDeviceSheetVisible(true)
        onDispose { viewModel.sessionManager.setDeviceSheetVisible(false) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        CastBottomSheetLayout(
            devices = devices,
            connectedDevice = connectedDevice,
            connectionState = connectionState,
            onDeviceSelected = { viewModel.sessionManager.connect(it) },
            onDisconnect = { viewModel.sessionManager.disconnect() },
        )
    }
}

@Composable
fun CastBottomSheetLayout(
    devices: List<Device>,
    connectedDevice: Device?,
    connectionState: CastConnectionState,
    onDeviceSelected: (Device) -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safePadding = rememberBottomSheetSafePadding()

    val paddingBottom = safePadding.bottom + MaterialTheme.spacings.default

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    start = safePadding.start,
                    end = safePadding.end,
                    bottom = paddingBottom,
                ),
    ) {
        Text(
            text =
                if (devices.isEmpty()) {
                    stringResource(CoreR.string.devices_searching)
                } else {
                    stringResource(CoreR.string.cast_select_device)
                },
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier =
                Modifier.padding(
                    horizontal = MaterialTheme.spacings.default,
                    vertical = MaterialTheme.spacings.medium,
                ),
        )

        LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )

        Spacer(Modifier.height(MaterialTheme.spacings.medium))

        if (devices.isNotEmpty()) {
            Text(
                text = stringResource(CoreR.string.cast_available_devices).uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(horizontal = MaterialTheme.spacings.default),
            )

            Spacer(Modifier.height(MaterialTheme.spacings.medium))

            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = MaterialTheme.spacings.medium),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.small),
            ) {
                items(
                    items = devices,
                    key = { it.id },
                    contentType = { "cast_device" },
                ) { device ->
                    val isConnected = device.id == connectedDevice?.id
                    val onClick =
                        remember(device, isConnected, onDisconnect, onDeviceSelected) {
                            {
                                if (isConnected) {
                                    onDisconnect()
                                } else {
                                    onDeviceSelected(device)
                                }
                            }
                        }
                    CastDeviceItem(
                        device = device,
                        connected = isConnected,
                        connectionState = connectionState,
                        onClick = onClick,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Spacer(Modifier.height(MaterialTheme.spacings.medium))
        }

        Text(
            text = stringResource(CoreR.string.devices_instruction),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = MaterialTheme.spacings.default),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CastBottomSheetSearchingPreview() {
    FindroidTheme {
        CastBottomSheetLayout(
            devices = emptyList(),
            connectedDevice = null,
            connectionState = CastConnectionState.DISCONNECTED,
            onDeviceSelected = {},
            onDisconnect = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CastBottomSheetPreview() {
    val devices =
        listOf(
            Device("1", "Living Room TV"),
            Device("2", "Bedroom"),
        )
    FindroidTheme {
        CastBottomSheetLayout(
            devices = devices,
            connectedDevice = null,
            connectionState = CastConnectionState.DISCONNECTED,
            onDeviceSelected = {},
            onDisconnect = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CastBottomSheetConnectingPreview() {
    val devices =
        listOf(
            Device("1", "Living Room TV"),
            Device("2", "Bedroom"),
        )
    FindroidTheme {
        CastBottomSheetLayout(
            devices = devices,
            connectedDevice = devices[0],
            connectionState = CastConnectionState.CONNECTING,
            onDeviceSelected = {},
            onDisconnect = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CastBottomSheetConnectedPreview() {
    val devices =
        listOf(
            Device("1", "Living Room TV"),
            Device("2", "Bedroom"),
        )
    FindroidTheme {
        CastBottomSheetLayout(
            devices = devices,
            connectedDevice = devices[0],
            connectionState = CastConnectionState.CONNECTED,
            onDeviceSelected = {},
            onDisconnect = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CastBottomSheetMixedPreview() {
    val devices =
        listOf(
            Device(
                id = "jf:s1",
                name = "Living Room Shield TV",
                source = DeviceSource.JELLYFIN_SESSION,
                subtitle = "Findroid TV · Now Playing",
                clientName = "Findroid TV",
            ),
            Device(
                id = "jf:s2",
                name = "Chrome Browser",
                source = DeviceSource.JELLYFIN_SESSION,
                subtitle = "Jellyfin Web",
                clientName = "Jellyfin Web",
            ),
            Device(
                id = "cast_1",
                name = "Bedroom Chromecast",
                source = DeviceSource.GOOGLE_CAST,
            ),
        )
    FindroidTheme {
        CastBottomSheetLayout(
            devices = devices,
            connectedDevice = devices[0],
            connectionState = CastConnectionState.CONNECTED,
            onDeviceSelected = {},
            onDisconnect = {},
        )
    }
}
