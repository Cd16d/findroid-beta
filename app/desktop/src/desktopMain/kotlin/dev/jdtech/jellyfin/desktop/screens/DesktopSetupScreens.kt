package dev.jdtech.jellyfin.desktop.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.EmeraldGreen
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.components.DesktopAccountUnlockOverlay
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.account_manage_tooltip
import dev.jdtech.jellyfin.desktop.resources.account_public_users_title
import dev.jdtech.jellyfin.desktop.resources.cancel
import dev.jdtech.jellyfin.desktop.resources.ic_alert_circle
import dev.jdtech.jellyfin.desktop.resources.ic_arrow_down
import dev.jdtech.jellyfin.desktop.resources.ic_arrow_left
import dev.jdtech.jellyfin.desktop.resources.ic_arrow_up
import dev.jdtech.jellyfin.desktop.resources.ic_check
import dev.jdtech.jellyfin.desktop.resources.ic_edit
import dev.jdtech.jellyfin.desktop.resources.ic_eye
import dev.jdtech.jellyfin.desktop.resources.ic_eye_off
import dev.jdtech.jellyfin.desktop.resources.ic_globe
import dev.jdtech.jellyfin.desktop.resources.ic_home
import dev.jdtech.jellyfin.desktop.resources.ic_lock
import dev.jdtech.jellyfin.desktop.resources.ic_logo
import dev.jdtech.jellyfin.desktop.resources.ic_plus
import dev.jdtech.jellyfin.desktop.resources.ic_rotate_ccw
import dev.jdtech.jellyfin.desktop.resources.ic_server
import dev.jdtech.jellyfin.desktop.resources.ic_server_off
import dev.jdtech.jellyfin.desktop.resources.ic_trash
import dev.jdtech.jellyfin.desktop.resources.ic_user
import dev.jdtech.jellyfin.desktop.resources.ic_user_settings
import dev.jdtech.jellyfin.desktop.resources.server_network_add
import dev.jdtech.jellyfin.desktop.resources.server_network_add_endpoint
import dev.jdtech.jellyfin.desktop.resources.server_network_auto_switch_summary
import dev.jdtech.jellyfin.desktop.resources.server_network_auto_switch_title
import dev.jdtech.jellyfin.desktop.resources.server_network_current_address
import dev.jdtech.jellyfin.desktop.resources.server_network_delete
import dev.jdtech.jellyfin.desktop.resources.server_network_edit
import dev.jdtech.jellyfin.desktop.resources.server_network_edit_endpoint
import dev.jdtech.jellyfin.desktop.resources.server_network_external_hint
import dev.jdtech.jellyfin.desktop.resources.server_network_external_info
import dev.jdtech.jellyfin.desktop.resources.server_network_external_title
import dev.jdtech.jellyfin.desktop.resources.server_network_invalid_url
import dev.jdtech.jellyfin.desktop.resources.server_network_local_endpoint_title
import dev.jdtech.jellyfin.desktop.resources.server_network_local_hint
import dev.jdtech.jellyfin.desktop.resources.server_network_local_info
import dev.jdtech.jellyfin.desktop.resources.server_network_local_not_configured
import dev.jdtech.jellyfin.desktop.resources.server_network_local_title
import dev.jdtech.jellyfin.desktop.resources.server_network_move_down
import dev.jdtech.jellyfin.desktop.resources.server_network_move_up
import dev.jdtech.jellyfin.desktop.resources.server_network_no_external
import dev.jdtech.jellyfin.desktop.resources.server_network_refresh_all
import dev.jdtech.jellyfin.desktop.resources.server_network_save
import dev.jdtech.jellyfin.desktop.resources.server_network_save_anyway
import dev.jdtech.jellyfin.desktop.resources.server_network_title
import dev.jdtech.jellyfin.desktop.resources.server_network_unreachable
import dev.jdtech.jellyfin.desktop.resources.server_network_unreachable_warning
import dev.jdtech.jellyfin.desktop.resources.setup_add_server
import dev.jdtech.jellyfin.desktop.resources.setup_add_user
import dev.jdtech.jellyfin.desktop.resources.setup_addresses_title
import dev.jdtech.jellyfin.desktop.resources.setup_back
import dev.jdtech.jellyfin.desktop.resources.setup_connect
import dev.jdtech.jellyfin.desktop.resources.setup_discovered_servers
import dev.jdtech.jellyfin.desktop.resources.setup_hide_password
import dev.jdtech.jellyfin.desktop.resources.setup_login_title
import dev.jdtech.jellyfin.desktop.resources.setup_or
import dev.jdtech.jellyfin.desktop.resources.setup_password_label
import dev.jdtech.jellyfin.desktop.resources.setup_quick_connect_hint
import dev.jdtech.jellyfin.desktop.resources.setup_quick_connect_loading
import dev.jdtech.jellyfin.desktop.resources.setup_quick_connect_refresh
import dev.jdtech.jellyfin.desktop.resources.setup_remove
import dev.jdtech.jellyfin.desktop.resources.setup_server_address_hint
import dev.jdtech.jellyfin.desktop.resources.setup_server_address_label
import dev.jdtech.jellyfin.desktop.resources.setup_server_subtitle
import dev.jdtech.jellyfin.desktop.resources.setup_servers_title
import dev.jdtech.jellyfin.desktop.resources.setup_show_password
import dev.jdtech.jellyfin.desktop.resources.setup_sign_in
import dev.jdtech.jellyfin.desktop.resources.setup_switch_server
import dev.jdtech.jellyfin.desktop.resources.setup_username_label
import dev.jdtech.jellyfin.desktop.resources.setup_users_title
import dev.jdtech.jellyfin.desktop.resources.setup_welcome_subtitle
import dev.jdtech.jellyfin.desktop.resources.setup_welcome_title
import dev.jdtech.jellyfin.models.ServerAddress
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.models.asString
import dev.jdtech.jellyfin.network.EndpointCheckStatus
import dev.jdtech.jellyfin.setup.presentation.addresses.SettingsServerNetworkAction
import dev.jdtech.jellyfin.setup.presentation.addresses.SettingsServerNetworkState
import dev.jdtech.jellyfin.setup.presentation.addresses.SettingsServerNetworkViewModel
import dev.jdtech.jellyfin.setup.presentation.addserver.AddServerAction
import dev.jdtech.jellyfin.setup.presentation.addserver.AddServerEvent
import dev.jdtech.jellyfin.setup.presentation.addserver.AddServerViewModel
import dev.jdtech.jellyfin.setup.presentation.login.LoginAction
import dev.jdtech.jellyfin.setup.presentation.login.LoginEvent
import dev.jdtech.jellyfin.setup.presentation.login.LoginState
import dev.jdtech.jellyfin.setup.presentation.login.LoginViewModel
import dev.jdtech.jellyfin.setup.presentation.servers.ServersAction
import dev.jdtech.jellyfin.setup.presentation.servers.ServersEvent
import dev.jdtech.jellyfin.setup.presentation.servers.ServersViewModel
import dev.jdtech.jellyfin.setup.presentation.users.UsersAction
import dev.jdtech.jellyfin.setup.presentation.users.UsersEvent
import dev.jdtech.jellyfin.setup.presentation.users.UsersViewModel
import dev.jdtech.jellyfin.utils.toOptimizedImageModel
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.viewmodel.koinViewModel

@Composable
private fun SetupFullBleedBackground(
    splashscreenUrl: String? = null,
    content: @Composable () -> Unit,
) {
    val fallbackBase = MaterialTheme.colorScheme.surfaceContainerLowest
    val fallbackAccent = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)

    Box(
        modifier =
            Modifier.fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(fallbackAccent, fallbackBase),
                    ),
                ),
    ) {
        if (!splashscreenUrl.isNullOrBlank()) {
            val optimizedSplashUrl =
                splashscreenUrl.toOptimizedImageModel(widthDp = 1280.dp, heightDp = 720.dp)
            AsyncImage(
                model = optimizedSplashUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Radial dark vignette scrim matching TV QuickConnectScreen
        Box(
            modifier =
                Modifier.fillMaxSize().drawBehind {
                    val side = minOf(size.width, size.height)
                    drawRect(
                        brush =
                            Brush.radialGradient(
                                colors =
                                    listOf(
                                        Color.Black.copy(alpha = 0.88f),
                                        Color.Black.copy(alpha = 0.55f),
                                        Color.Black.copy(alpha = 0.25f),
                                    ),
                                center = Offset(size.width * 0.5f, size.height * 0.5f),
                                radius = side * 1.15f,
                            ),
                    )
                },
        )

        content()
    }
}

@Composable
private fun SetupCardContainer(
    title: String,
    subtitle: String? = null,
    splashscreenUrl: String? = null,
    onBack: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    SetupFullBleedBackground(splashscreenUrl = splashscreenUrl) {
        Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f),
                tonalElevation = 6.dp,
                shadowElevation = 18.dp,
                modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(32.dp).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (onBack != null) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_arrow_left),
                                    contentDescription = stringResource(Res.string.setup_back),
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.size(48.dp))
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Image(
                            painter = painterResource(Res.drawable.ic_logo),
                            contentDescription = null,
                            modifier = Modifier.size(42.dp),
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Spacer(modifier = Modifier.size(48.dp))
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    content()
                }
            }
        }
    }
}

@Composable
fun DesktopAddServerScreen(
    onSuccess: () -> Unit,
    onBack: (() -> Unit)? = null,
    viewModel: AddServerViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsState()
    var address by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        viewModel.discoverServers()
        viewModel.events.collect { event ->
            if (event is AddServerEvent.Success) onSuccess()
        }
    }

    DesktopAddServerContent(
        address = address,
        onAddressChange = { address = it },
        isLoading = state.isLoading,
        errorText = state.error?.firstOrNull()?.asString(),
        discoveredNames = state.discoveredServers.map { it.name to it.address },
        onConnect = { viewModel.onAction(AddServerAction.OnConnectClick(it)) },
        onBack = onBack,
    )
}

@Composable
private fun DesktopAddServerContent(
    address: String,
    onAddressChange: (String) -> Unit,
    isLoading: Boolean,
    errorText: String?,
    discoveredNames: List<Pair<String, String>>,
    onConnect: (String) -> Unit,
    onBack: (() -> Unit)?,
) {
    SetupCardContainer(
        title = stringResource(Res.string.setup_welcome_title),
        subtitle = stringResource(Res.string.setup_welcome_subtitle),
        onBack = onBack,
    ) {
        OutlinedTextField(
            value = address,
            onValueChange = onAddressChange,
            leadingIcon = {
                Icon(
                    painter = painterResource(Res.drawable.ic_server),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            },
            label = { Text(stringResource(Res.string.setup_server_address_label)) },
            placeholder = { Text(stringResource(Res.string.setup_server_address_hint)) },
            singleLine = true,
            enabled = !isLoading,
            isError = errorText != null,
            keyboardOptions =
                KeyboardOptions(
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go,
                ),
            keyboardActions =
                KeyboardActions(
                    onGo = { if (address.isNotBlank() && !isLoading) onConnect(address.trim()) },
                ),
            modifier = Modifier.fillMaxWidth(),
        )
        if (errorText != null) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Button(
            onClick = { onConnect(address.trim()) },
            enabled = address.isNotBlank() && !isLoading,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().height(46.dp),
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Text(stringResource(Res.string.setup_connect))
            }
        }
        if (discoveredNames.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(Res.string.setup_discovered_servers),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    discoveredNames.forEachIndexed { index, (name, url) ->
                        Surface(
                            onClick = {
                                onAddressChange(url)
                                onConnect(url)
                            },
                            shape = CentralShapes.getGroupShape(index, discoveredNames.size),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_server),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column {
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = url,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DesktopLoginScreen(
    onSuccess: () -> Unit,
    onChangeServer: () -> Unit,
    onBack: (() -> Unit)? = null,
    prefilledUsername: String = "",
    viewModel: LoginViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.loadServer()
        viewModel.loadDisclaimer()
        viewModel.loadQuickConnectEnabled()
        viewModel.loadBranding()
        viewModel.events.collect { event ->
            if (event is LoginEvent.Success) onSuccess()
        }
    }

    LaunchedEffect(state.quickConnectEnabled) {
        if (state.quickConnectEnabled && state.quickConnectCode == null) {
            viewModel.onAction(LoginAction.OnQuickConnectClick)
        }
    }

    DesktopLoginContent(
        state = state,
        prefilledUsername = prefilledUsername,
        onLogin = { username, password ->
            viewModel.onAction(LoginAction.OnLoginClick(username.trim(), password))
        },
        onRefreshQuickConnect = { viewModel.onAction(LoginAction.OnRefreshQuickConnect) },
        onChangeServer = onChangeServer,
        onBack = onBack,
    )
}

@Composable
private fun DesktopLoginContent(
    state: LoginState,
    onLogin: (username: String, password: String) -> Unit,
    onRefreshQuickConnect: () -> Unit,
    onChangeServer: () -> Unit,
    onBack: (() -> Unit)? = null,
    prefilledUsername: String = "",
) {
    var username by remember(prefilledUsername) { mutableStateOf(prefilledUsername) }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    val doLogin = {
        if (username.isNotBlank() && !state.isLoading) {
            onLogin(username, password)
        }
    }

    SetupFullBleedBackground(splashscreenUrl = state.splashscreenUrl) {
        Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f),
                tonalElevation = 6.dp,
                shadowElevation = 18.dp,
                modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(32.dp).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Header row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (onBack != null) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_arrow_left),
                                    contentDescription = stringResource(Res.string.setup_back),
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.size(48.dp))
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = stringResource(Res.string.setup_login_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Spacer(modifier = Modifier.size(48.dp))
                    }

                    state.serverName
                        ?.takeIf { it.isNotBlank() }
                        ?.let { serverName ->
                            Text(
                                text = stringResource(Res.string.setup_server_subtitle, serverName),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }

                    // Immediate Quick Connect block modeled after TV QuickConnectScreen
                    if (state.quickConnectEnabled) {
                        Surface(
                            shape = CentralShapes.GroupSingle,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                QuickConnectCodeDisplay(code = state.quickConnectCode)
                                Text(
                                    text =
                                        if (state.quickConnectCode == null) {
                                            stringResource(Res.string.setup_quick_connect_loading)
                                        } else {
                                            stringResource(Res.string.setup_quick_connect_hint)
                                        },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                TextButton(onClick = onRefreshQuickConnect) {
                                    Icon(
                                        painter = painterResource(Res.drawable.ic_rotate_ccw),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(Res.string.setup_quick_connect_refresh))
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            HorizontalDivider(
                                modifier = Modifier.weight(1f).padding(end = 12.dp),
                            )
                            Text(
                                text = stringResource(Res.string.setup_or),
                                color = DividerDefaults.color,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            HorizontalDivider(
                                modifier = Modifier.weight(1f).padding(start = 12.dp),
                            )
                        }
                    }

                    // Manual Username & Password form directly below
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_user),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            label = { Text(stringResource(Res.string.setup_username_label)) },
                            singleLine = true,
                            isError = state.error != null,
                            enabled = !state.isLoading,
                            keyboardOptions =
                                KeyboardOptions(
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Text,
                                    imeAction = ImeAction.Next,
                                ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_lock),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        painter =
                                            painterResource(
                                                if (passwordVisible) Res.drawable.ic_eye_off
                                                else Res.drawable.ic_eye,
                                            ),
                                        contentDescription =
                                            stringResource(
                                                if (passwordVisible) Res.string.setup_hide_password
                                                else Res.string.setup_show_password,
                                            ),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            },
                            label = { Text(stringResource(Res.string.setup_password_label)) },
                            singleLine = true,
                            visualTransformation =
                                if (passwordVisible) VisualTransformation.None
                                else PasswordVisualTransformation(),
                            isError = state.error != null,
                            enabled = !state.isLoading,
                            keyboardOptions =
                                KeyboardOptions(
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Go,
                                ),
                            keyboardActions = KeyboardActions(onGo = { doLogin() }),
                            supportingText =
                                state.error?.let { error ->
                                    {
                                        Text(
                                            text = error.asString(),
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Button(
                        onClick = doLogin,
                        enabled = username.isNotBlank() && !state.isLoading,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                    ) {
                        if (state.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Text(stringResource(Res.string.setup_sign_in))
                        }
                    }

                    state.disclaimer
                        ?.takeIf { it.isNotBlank() }
                        ?.let { disclaimer ->
                            Text(
                                text = disclaimer,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }

                    TextButton(onClick = onChangeServer) {
                        Text(stringResource(Res.string.setup_switch_server))
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickConnectCodeDisplay(code: String?) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until 6) {
            val char = code?.getOrNull(i) ?: '0'
            Box(
                modifier = Modifier.width(42.dp),
                contentAlignment = Alignment.Center,
            ) {
                QuickConnectChar(
                    char = char,
                    isLoading = code == null,
                )
            }
        }
    }
}

@Composable
private fun QuickConnectChar(
    char: Char,
    isLoading: Boolean,
) {
    var displayChar by remember { mutableStateOf('0') }
    val rotation = remember { Animatable(0f) }

    LaunchedEffect(isLoading, char) {
        if (isLoading) {
            displayChar = ('0'..'9').random()
            delay(Random.nextLong(0, 100).milliseconds)

            while (isActive) {
                displayChar = ('0'..'9').random()
                rotation.animateTo(
                    targetValue = rotation.value + 360f,
                    animationSpec =
                        tween(
                            durationMillis = Random.nextInt(600, 1000),
                            easing = LinearEasing,
                        ),
                )
            }
        } else {
            displayChar = char
            rotation.animateTo(
                targetValue = 0f,
                animationSpec =
                    tween(
                        durationMillis = Random.nextInt(600, 1000),
                        easing = FastOutSlowInEasing,
                    ),
            )
        }
    }

    Text(
        text = displayChar.toString(),
        style = MaterialTheme.typography.displayMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.graphicsLayer { rotationX = rotation.value },
    )
}

@Composable
fun DesktopServersScreen(
    onAddServer: () -> Unit,
    onServerActivated: () -> Unit,
    onManageAddresses: (String) -> Unit,
    onBack: (() -> Unit)? = null,
    viewModel: ServersViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(Unit) {
        viewModel.loadServers()
        viewModel.events.collect { event ->
            when (event) {
                ServersEvent.ServerActivated,
                ServersEvent.ServerChanged,
                ServersEvent.AddressChanged -> onServerActivated()
            }
        }
    }
    DesktopServersContent(
        servers =
            state.servers.map { sw ->
                Triple(sw.server.id, sw.server.name, sw.addresses.firstOrNull()?.address)
            },
        onSelectServer = { id -> viewModel.onAction(ServersAction.OnServerClick(id)) },
        onDeleteServer = { id -> viewModel.onAction(ServersAction.DeleteServer(id)) },
        onManageAddresses = onManageAddresses,
        onAddServer = onAddServer,
        onBack = onBack,
    )
}

@Composable
private fun DesktopServersContent(
    servers: List<Triple<String, String, String?>>,
    onSelectServer: (String) -> Unit,
    onDeleteServer: (String) -> Unit,
    onManageAddresses: (String) -> Unit,
    onAddServer: () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    SetupCardContainer(
        title = stringResource(Res.string.setup_servers_title),
        onBack = onBack,
    ) {
        if (servers.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                servers.forEachIndexed { index, (id, name, url) ->
                    Surface(
                        onClick = { onSelectServer(id) },
                        shape = CentralShapes.getGroupShape(index, servers.size),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_server),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (url != null) {
                                    Text(
                                        text = url,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { onManageAddresses(id) }) {
                                    Text(stringResource(Res.string.setup_addresses_title))
                                }
                                IconButton(onClick = { onDeleteServer(id) }) {
                                    Icon(
                                        painter = painterResource(Res.drawable.ic_trash),
                                        contentDescription =
                                            stringResource(Res.string.setup_remove),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Button(
            onClick = onAddServer,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().height(46.dp),
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_plus),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(stringResource(Res.string.setup_add_server))
        }
    }
}

private sealed interface DesktopNetworkEndpointDialogMode {
    data object EditLocal : DesktopNetworkEndpointDialogMode

    data object AddExternal : DesktopNetworkEndpointDialogMode

    data class EditExternal(val address: ServerAddress, val index: Int) :
        DesktopNetworkEndpointDialogMode
}

private fun isValidHttpEndpointUrl(raw: String): Boolean = runCatching {
    val uri = java.net.URI(raw)
    val scheme = uri.scheme?.lowercase()
    (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
}
    .getOrDefault(false)

@Composable
fun DesktopServerAddressesScreen(
    serverId: String,
    onBack: () -> Unit,
    viewModel: SettingsServerNetworkViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(serverId) { viewModel.load(serverId) }
    DesktopServerAddressesContent(
        state = state,
        onTestUrl = viewModel::testEndpointUrl,
        onAction = viewModel::onAction,
        onBack = onBack,
    )
}

@Composable
private fun DesktopServerAddressesContent(
    state: SettingsServerNetworkState,
    onAction: (SettingsServerNetworkAction) -> Unit,
    onBack: () -> Unit,
    onTestUrl: suspend (String) -> Boolean = { true },
) {
    var dialogMode by remember { mutableStateOf<DesktopNetworkEndpointDialogMode?>(null) }

    SetupCardContainer(
        title = state.serverName.ifBlank { stringResource(Res.string.server_network_title) },
        onBack = onBack,
    ) {
        // 1. Current server address
        val activeUrl = state.activeAddressUrl
        Column(modifier = Modifier.fillMaxWidth()) {
            DesktopNetworkSectionLabel(
                title = stringResource(Res.string.server_network_current_address),
                leadingIcon = {
                    Icon(
                        painter = painterResource(Res.drawable.ic_globe),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = CentralShapes.GroupSingle,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    when {
                        state.isCheckingConnection -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                            )
                        }
                        state.isOffline || activeUrl == null -> {
                            Icon(
                                painter = painterResource(Res.drawable.ic_server_off),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        else -> {
                            Box(
                                modifier =
                                    Modifier.size(20.dp).clip(CircleShape).background(EmeraldGreen),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_check),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = activeUrl ?: stringResource(Res.string.server_network_unreachable),
                        style =
                            MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Medium,
                            ),
                        color =
                            if (state.isOffline || activeUrl == null) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // 2. Automatic URL switching toggle
        Surface(
            onClick = {
                onAction(SettingsServerNetworkAction.ToggleAutoSwitch(!state.autoSwitchEnabled))
            },
            shape = CentralShapes.GroupSingle,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(Res.string.server_network_auto_switch_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(Res.string.server_network_auto_switch_summary),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                Switch(
                    checked = state.autoSwitchEnabled,
                    onCheckedChange = {
                        onAction(SettingsServerNetworkAction.ToggleAutoSwitch(it))
                    },
                )
            }
        }

        // 3. Local network card
        val localAddr = state.localAddress
        Column(modifier = Modifier.fillMaxWidth()) {
            DesktopNetworkSectionLabel(
                title = stringResource(Res.string.server_network_local_title),
            )
            Spacer(modifier = Modifier.height(8.dp))

            Surface(
                shape = CentralShapes.GroupTop,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(Res.string.server_network_local_info),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Surface(
                shape = CentralShapes.GroupMiddle,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .then(
                                if (!state.autoSwitchEnabled && localAddr != null) {
                                    Modifier.clickable {
                                        onAction(
                                            SettingsServerNetworkAction.SelectManualEndpoint(
                                                localAddr.id,
                                            ),
                                        )
                                    }
                                } else {
                                    Modifier
                                },
                            )
                            .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_home),
                            contentDescription = null,
                            tint =
                                if (localAddr != null) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                },
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text =
                            localAddr?.address
                                ?: stringResource(Res.string.server_network_local_not_configured),
                        style =
                            if (localAddr != null) {
                                MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                )
                            } else {
                                MaterialTheme.typography.bodyMedium
                            },
                        color =
                            if (localAddr != null) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Surface(
                shape = CentralShapes.GroupBottom,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    if (localAddr == null) {
                        OutlinedButton(
                            onClick = { dialogMode = DesktopNetworkEndpointDialogMode.EditLocal },
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_plus),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(Res.string.server_network_add))
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    dialogMode = DesktopNetworkEndpointDialogMode.EditLocal
                                },
                                shape = CircleShape,
                                modifier = Modifier.weight(1f).height(44.dp),
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_edit),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(Res.string.server_network_edit))
                            }
                            OutlinedButton(
                                onClick = {
                                    onAction(SettingsServerNetworkAction.ClearLocalEndpoint)
                                },
                                shape = CircleShape,
                                colors =
                                    ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error,
                                    ),
                                border =
                                    BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.error.copy(alpha = 0.5f),
                                    ),
                                modifier = Modifier.weight(1f).height(44.dp),
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_trash),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(Res.string.server_network_delete))
                            }
                        }
                    }
                }
            }
        }

        // 4. External network card
        val externalList = state.externalAddresses
        val totalCount = (if (localAddr != null) 1 else 0) + externalList.size
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DesktopNetworkSectionLabel(
                    title = stringResource(Res.string.server_network_external_title),
                )
                TextButton(
                    onClick = { onAction(SettingsServerNetworkAction.RefreshAll) },
                ) {
                    Text(stringResource(Res.string.server_network_refresh_all))
                }
            }
            Spacer(modifier = Modifier.height(4.dp))

            Surface(
                shape = CentralShapes.GroupTop,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(Res.string.server_network_external_info),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }

            if (externalList.isEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Surface(
                    shape = CentralShapes.GroupMiddle,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(Res.string.server_network_no_external),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                externalList.forEachIndexed { index, address ->
                    Spacer(modifier = Modifier.height(2.dp))
                    val status = state.statuses[address.id] ?: EndpointCheckStatus.UNKNOWN
                    Surface(
                        shape = CentralShapes.GroupMiddle,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .then(
                                        if (!state.autoSwitchEnabled) {
                                            Modifier.clickable {
                                                onAction(
                                                    SettingsServerNetworkAction
                                                        .SelectManualEndpoint(address.id),
                                                )
                                            }
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier =
                                    Modifier.size(32.dp).clip(CircleShape).clickable {
                                        onAction(
                                            SettingsServerNetworkAction.ProbeSingle(address.id),
                                        )
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                DesktopEndpointStatusIcon(status = status)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = address.address,
                                style =
                                    MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = FontFamily.Monospace,
                                    ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            dialogMode =
                                                DesktopNetworkEndpointDialogMode.EditExternal(
                                                    address = address,
                                                    index = index,
                                                )
                                        },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            painter = painterResource(Res.drawable.ic_edit),
                                            contentDescription =
                                                stringResource(
                                                    Res.string.server_network_edit_endpoint,
                                                ),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    if (totalCount > 1) {
                                        IconButton(
                                            onClick = {
                                                onAction(
                                                    SettingsServerNetworkAction
                                                        .DeleteExternalEndpoint(address.id),
                                                )
                                            },
                                            modifier = Modifier.size(32.dp),
                                        ) {
                                            Icon(
                                                painter = painterResource(Res.drawable.ic_trash),
                                                contentDescription =
                                                    stringResource(
                                                        Res.string.server_network_delete,
                                                    ),
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            if (externalList.size > 1) {
                                Spacer(modifier = Modifier.width(4.dp))
                                IconButton(
                                    onClick = {
                                        onAction(
                                            SettingsServerNetworkAction.ReorderExternalEndpoints(
                                                index,
                                                index - 1,
                                            ),
                                        )
                                    },
                                    enabled = index > 0,
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(Res.drawable.ic_arrow_up),
                                        contentDescription =
                                            stringResource(Res.string.server_network_move_up),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        onAction(
                                            SettingsServerNetworkAction.ReorderExternalEndpoints(
                                                index,
                                                index + 1,
                                            ),
                                        )
                                    },
                                    enabled = index < externalList.lastIndex,
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(Res.drawable.ic_arrow_down),
                                        contentDescription =
                                            stringResource(Res.string.server_network_move_down),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Surface(
                shape = CentralShapes.GroupBottom,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    OutlinedButton(
                        onClick = { dialogMode = DesktopNetworkEndpointDialogMode.AddExternal },
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_plus),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(Res.string.server_network_add_endpoint))
                    }
                }
            }
        }
    }

    dialogMode?.let { mode ->
        val initialValue =
            when (mode) {
                DesktopNetworkEndpointDialogMode.EditLocal -> state.localAddress?.address.orEmpty()
                DesktopNetworkEndpointDialogMode.AddExternal -> ""
                is DesktopNetworkEndpointDialogMode.EditExternal -> mode.address.address
            }
        val title =
            when (mode) {
                DesktopNetworkEndpointDialogMode.EditLocal ->
                    stringResource(Res.string.server_network_local_endpoint_title)
                DesktopNetworkEndpointDialogMode.AddExternal ->
                    stringResource(Res.string.server_network_add_endpoint)
                is DesktopNetworkEndpointDialogMode.EditExternal ->
                    stringResource(Res.string.server_network_edit_endpoint)
            }
        val hint =
            when (mode) {
                DesktopNetworkEndpointDialogMode.EditLocal ->
                    stringResource(Res.string.server_network_local_hint)
                DesktopNetworkEndpointDialogMode.AddExternal,
                is DesktopNetworkEndpointDialogMode.EditExternal ->
                    stringResource(Res.string.server_network_external_hint)
            }

        DesktopEndpointEditDialog(
            title = title,
            hint = hint,
            initialUrl = initialValue,
            canMoveUp = mode is DesktopNetworkEndpointDialogMode.EditExternal && mode.index > 0,
            canMoveDown =
                mode is DesktopNetworkEndpointDialogMode.EditExternal &&
                    mode.index < state.externalAddresses.lastIndex,
            testBeforeSave = mode !is DesktopNetworkEndpointDialogMode.EditLocal,
            onTestUrl = onTestUrl,
            onMoveUp = {
                if (mode is DesktopNetworkEndpointDialogMode.EditExternal) {
                    onAction(
                        SettingsServerNetworkAction.ReorderExternalEndpoints(
                            mode.index,
                            mode.index - 1,
                        ),
                    )
                    dialogMode = null
                }
            },
            onMoveDown = {
                if (mode is DesktopNetworkEndpointDialogMode.EditExternal) {
                    onAction(
                        SettingsServerNetworkAction.ReorderExternalEndpoints(
                            mode.index,
                            mode.index + 1,
                        ),
                    )
                    dialogMode = null
                }
            },
            onSave = { url ->
                when (mode) {
                    DesktopNetworkEndpointDialogMode.EditLocal ->
                        onAction(SettingsServerNetworkAction.SaveLocalEndpoint(url))
                    DesktopNetworkEndpointDialogMode.AddExternal ->
                        onAction(SettingsServerNetworkAction.AddExternalEndpoint(url))
                    is DesktopNetworkEndpointDialogMode.EditExternal ->
                        onAction(
                            SettingsServerNetworkAction.EditExternalEndpoint(mode.address.id, url),
                        )
                }
                dialogMode = null
            },
            onDismiss = { dialogMode = null },
        )
    }
}

@Composable
private fun DesktopNetworkSectionLabel(
    title: String,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        leadingIcon?.invoke()
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DesktopEndpointStatusIcon(
    status: EndpointCheckStatus,
    modifier: Modifier = Modifier,
) {
    when (status) {
        EndpointCheckStatus.CHECKING -> {
            CircularProgressIndicator(modifier = modifier.size(18.dp), strokeWidth = 2.dp)
        }
        EndpointCheckStatus.REACHABLE -> {
            Box(
                modifier = modifier.size(20.dp).clip(CircleShape).background(EmeraldGreen),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_check),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        EndpointCheckStatus.UNREACHABLE -> {
            Icon(
                painter = painterResource(Res.drawable.ic_alert_circle),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = modifier.size(20.dp),
            )
        }
        EndpointCheckStatus.UNKNOWN -> {
            Icon(
                painter = painterResource(Res.drawable.ic_globe),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun DesktopEndpointEditDialog(
    title: String,
    hint: String,
    initialUrl: String,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    testBeforeSave: Boolean,
    onTestUrl: suspend (String) -> Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var urlText by remember(initialUrl) { mutableStateOf(initialUrl) }
    var isTesting by remember { mutableStateOf(false) }
    var showInvalidSyntax by remember { mutableStateOf(false) }
    var unreachableConfirmed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = urlText,
                    onValueChange = {
                        urlText = it
                        showInvalidSyntax = false
                        unreachableConfirmed = false
                    },
                    placeholder = { Text(hint) },
                    singleLine = true,
                    isError = showInvalidSyntax,
                    keyboardOptions =
                        KeyboardOptions(
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Uri,
                        ),
                    supportingText =
                        when {
                            showInvalidSyntax -> {
                                { Text(stringResource(Res.string.server_network_invalid_url)) }
                            }
                            unreachableConfirmed -> {
                                {
                                    Text(
                                        text =
                                            stringResource(
                                                Res.string.server_network_unreachable_warning,
                                            ),
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                            else -> null
                        },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (canMoveUp || canMoveDown) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (canMoveUp) {
                            TextButton(onClick = onMoveUp) {
                                Text(stringResource(Res.string.server_network_move_up))
                            }
                        }
                        if (canMoveDown) {
                            TextButton(onClick = onMoveDown) {
                                Text(stringResource(Res.string.server_network_move_down))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isTesting,
                onClick = {
                    val trimmed = urlText.trim().trimEnd('/')
                    if (!isValidHttpEndpointUrl(trimmed)) {
                        showInvalidSyntax = true
                        return@Button
                    }
                    if (!testBeforeSave || unreachableConfirmed) {
                        onSave(trimmed)
                        return@Button
                    }
                    isTesting = true
                    scope.launch {
                        val reachable = onTestUrl(trimmed)
                        isTesting = false
                        if (reachable) {
                            onSave(trimmed)
                        } else {
                            unreachableConfirmed = true
                        }
                    }
                },
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    stringResource(
                        if (unreachableConfirmed) Res.string.server_network_save_anyway
                        else Res.string.server_network_save,
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
        },
    )
}

@Composable
fun DesktopUsersScreen(
    onNavigateHome: () -> Unit,
    onAddUser: () -> Unit,
    onChangeServer: () -> Unit,
    onBack: (() -> Unit)? = null,
    onManageUser: (kotlin.uuid.Uuid) -> Unit = {},
    onPublicUserClick: (String) -> Unit = {},
    viewModel: UsersViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsState()
    var pendingUnlockUser by remember { mutableStateOf<User?>(null) }

    LaunchedEffect(Unit) {
        viewModel.loadUsers(includePublicUsers = true)
        viewModel.events.collect { event ->
            when (event) {
                UsersEvent.NavigateToHome -> onNavigateHome()
                is UsersEvent.RequireUnlock -> pendingUnlockUser = event.user
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        DesktopUsersContent(
            users = state.users,
            publicUsers = state.publicUsers,
            avatarModels = state.avatarModels,
            onSelectUser = { id -> viewModel.onAction(UsersAction.OnUserClick(id)) },
            onManageUser = onManageUser,
            onDeleteUser = { id -> viewModel.onAction(UsersAction.OnDeleteUser(id)) },
            onPublicUserClick = onPublicUserClick,
            onAddUser = onAddUser,
            onChangeServer = onChangeServer,
            onBack = onBack,
        )

        pendingUnlockUser?.let { target ->
            DesktopAccountUnlockOverlay(
                user = target,
                isDismissible = true,
                onUnlocked = { unlockedId ->
                    pendingUnlockUser = null
                    viewModel.confirmUserUnlocked(unlockedId)
                },
                onAccountRemoved = {
                    pendingUnlockUser = null
                    viewModel.loadUsers(includePublicUsers = true)
                },
                onDismiss = { pendingUnlockUser = null },
            )
        }
    }
}

@Composable
private fun DesktopUsersContent(
    users: List<User>,
    publicUsers: List<User> = emptyList(),
    avatarModels: Map<kotlin.uuid.Uuid, Any?> = emptyMap(),
    onSelectUser: (kotlin.uuid.Uuid) -> Unit,
    onManageUser: (kotlin.uuid.Uuid) -> Unit = {},
    onDeleteUser: (kotlin.uuid.Uuid) -> Unit,
    onPublicUserClick: (String) -> Unit = {},
    onAddUser: () -> Unit,
    onChangeServer: () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    SetupCardContainer(
        title = stringResource(Res.string.setup_users_title),
        onBack = onBack,
    ) {
        if (users.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                users.forEachIndexed { index, user ->
                    Surface(
                        onClick = { onSelectUser(user.id) },
                        shape = CentralShapes.getGroupShape(index, users.size),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            UserAvatar(
                                name = user.name,
                                imageUrl = avatarModels[user.id],
                                size = 40.dp,
                                isLocked = user.isLocked,
                            )
                            Text(
                                text = user.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(onClick = { onManageUser(user.id) }) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_user_settings),
                                    contentDescription =
                                        stringResource(Res.string.account_manage_tooltip),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(onClick = { onDeleteUser(user.id) }) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_trash),
                                    contentDescription = stringResource(Res.string.setup_remove),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        if (publicUsers.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(Res.string.account_public_users_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp, top = 4.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    publicUsers.forEachIndexed { index, user ->
                        Surface(
                            onClick = { onPublicUserClick(user.name) },
                            shape = CentralShapes.getGroupShape(index, publicUsers.size),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                UserAvatar(
                                    name = user.name,
                                    imageUrl = avatarModels[user.id],
                                    size = 36.dp,
                                )
                                Text(
                                    text = user.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
        Button(
            onClick = onAddUser,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().height(46.dp),
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_plus),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(stringResource(Res.string.setup_add_user))
        }
        TextButton(onClick = onChangeServer) {
            Text(stringResource(Res.string.setup_switch_server))
        }
    }
}

@Preview
@Composable
private fun DesktopAddServerPreview() {
    SharedFindroidTheme(darkTheme = true) {
        DesktopAddServerContent(
            address = "",
            onAddressChange = {},
            isLoading = false,
            errorText = null,
            discoveredNames =
                listOf(
                    "Home Jellyfin" to "http://192.168.1.10:8096",
                    "Remote Media" to "https://media.example.com",
                ),
            onConnect = {},
            onBack = null,
        )
    }
}

@Preview
@Composable
private fun DesktopLoginQuickConnectPreview() {
    SharedFindroidTheme(darkTheme = true) {
        DesktopLoginContent(
            state =
                LoginState(
                    serverName = "Home Jellyfin",
                    quickConnectEnabled = true,
                    quickConnectCode = "482913",
                    disclaimer = "Private family server",
                ),
            onLogin = { _, _ -> },
            onRefreshQuickConnect = {},
            onChangeServer = {},
        )
    }
}

@Preview
@Composable
private fun DesktopLoginQuickConnectLoadingPreview() {
    SharedFindroidTheme(darkTheme = true) {
        DesktopLoginContent(
            state =
                LoginState(
                    serverName = "Home Jellyfin",
                    quickConnectEnabled = true,
                    quickConnectCode = null,
                ),
            onLogin = { _, _ -> },
            onRefreshQuickConnect = {},
            onChangeServer = {},
        )
    }
}

@Preview
@Composable
private fun DesktopServersPreview() {
    SharedFindroidTheme(darkTheme = true) {
        DesktopServersContent(
            servers =
                listOf(
                    Triple("1", "Home Jellyfin", "http://192.168.1.10:8096"),
                    Triple("2", "Remote Server", "https://media.example.com"),
                ),
            onSelectServer = {},
            onDeleteServer = {},
            onManageAddresses = {},
            onAddServer = {},
        )
    }
}

@Preview
@Composable
private fun DesktopServerAddressesPreview() {
    val localId = kotlin.uuid.Uuid.random()
    val extId = kotlin.uuid.Uuid.random()
    val ext2Id = kotlin.uuid.Uuid.random()
    SharedFindroidTheme(darkTheme = true) {
        DesktopServerAddressesContent(
            state =
                SettingsServerNetworkState(
                    serverId = "s1",
                    serverName = "Home Jellyfin",
                    autoSwitchEnabled = true,
                    isActiveServer = true,
                    isOffline = false,
                    activeAddressUrl = "http://192.168.1.10:8096",
                    isActiveAddressLocal = true,
                    currentAddressId = localId,
                    localAddress =
                        ServerAddress(
                            id = localId,
                            serverId = "s1",
                            address = "http://192.168.1.10:8096",
                            isLocal = true,
                        ),
                    externalAddresses =
                        listOf(
                            ServerAddress(
                                id = extId,
                                serverId = "s1",
                                address = "https://jellyfin.example.com",
                                isLocal = false,
                                priority = 0,
                            ),
                            ServerAddress(
                                id = ext2Id,
                                serverId = "s1",
                                address = "http://100.64.0.10:8096",
                                isLocal = false,
                                priority = 1,
                            ),
                        ),
                    statuses =
                        mapOf(
                            localId to EndpointCheckStatus.REACHABLE,
                            extId to EndpointCheckStatus.REACHABLE,
                            ext2Id to EndpointCheckStatus.UNREACHABLE,
                        ),
                    isLoading = false,
                ),
            onAction = {},
            onBack = {},
        )
    }
}

@Preview
@Composable
private fun DesktopServerAddressesOfflinePreview() {
    val extId = kotlin.uuid.Uuid.random()
    SharedFindroidTheme(darkTheme = true) {
        DesktopServerAddressesContent(
            state =
                SettingsServerNetworkState(
                    serverId = "s1",
                    serverName = "Home Jellyfin",
                    autoSwitchEnabled = false,
                    isActiveServer = true,
                    isOffline = true,
                    activeAddressUrl = null,
                    currentAddressId = extId,
                    localAddress = null,
                    externalAddresses =
                        listOf(
                            ServerAddress(
                                id = extId,
                                serverId = "s1",
                                address = "https://jellyfin.example.com",
                                isLocal = false,
                                priority = 0,
                            ),
                        ),
                    statuses = mapOf(extId to EndpointCheckStatus.UNREACHABLE),
                    isLoading = false,
                ),
            onAction = {},
            onBack = {},
        )
    }
}

@Preview
@Composable
private fun DesktopUsersPreview() {
    SharedFindroidTheme(darkTheme = true) {
        DesktopUsersContent(
            users =
                listOf(
                    User(id = kotlin.uuid.Uuid.random(), name = "David", serverId = "s1"),
                    User(
                        id = kotlin.uuid.Uuid.random(),
                        name = "Alice",
                        serverId = "s1",
                        lockType = "PIN",
                        lockHash = "h",
                        lockSalt = "s",
                    ),
                ),
            publicUsers =
                listOf(
                    User(id = kotlin.uuid.Uuid.random(), name = "Guest", serverId = "s1"),
                ),
            onSelectUser = {},
            onDeleteUser = {},
            onAddUser = {},
            onChangeServer = {},
        )
    }
}
