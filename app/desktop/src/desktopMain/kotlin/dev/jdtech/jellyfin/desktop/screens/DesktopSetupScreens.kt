package dev.jdtech.jellyfin.desktop.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material3.Button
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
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
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.components.DesktopAccountUnlockOverlay
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.account_manage_tooltip
import dev.jdtech.jellyfin.desktop.resources.account_public_users_title
import dev.jdtech.jellyfin.desktop.resources.ic_arrow_down
import dev.jdtech.jellyfin.desktop.resources.ic_arrow_left
import dev.jdtech.jellyfin.desktop.resources.ic_arrow_up
import dev.jdtech.jellyfin.desktop.resources.ic_eye
import dev.jdtech.jellyfin.desktop.resources.ic_eye_off
import dev.jdtech.jellyfin.desktop.resources.ic_lock
import dev.jdtech.jellyfin.desktop.resources.ic_logo
import dev.jdtech.jellyfin.desktop.resources.ic_plus
import dev.jdtech.jellyfin.desktop.resources.ic_rotate_ccw
import dev.jdtech.jellyfin.desktop.resources.ic_server
import dev.jdtech.jellyfin.desktop.resources.ic_trash
import dev.jdtech.jellyfin.desktop.resources.ic_user
import dev.jdtech.jellyfin.desktop.resources.ic_user_settings
import dev.jdtech.jellyfin.desktop.resources.server_network_active_badge
import dev.jdtech.jellyfin.desktop.resources.server_network_add_external
import dev.jdtech.jellyfin.desktop.resources.server_network_auto_switch
import dev.jdtech.jellyfin.desktop.resources.server_network_auto_switch_sub
import dev.jdtech.jellyfin.desktop.resources.server_network_clear
import dev.jdtech.jellyfin.desktop.resources.server_network_external_section
import dev.jdtech.jellyfin.desktop.resources.server_network_local_hint
import dev.jdtech.jellyfin.desktop.resources.server_network_local_section
import dev.jdtech.jellyfin.desktop.resources.server_network_move_down
import dev.jdtech.jellyfin.desktop.resources.server_network_move_up
import dev.jdtech.jellyfin.desktop.resources.server_network_refresh_all
import dev.jdtech.jellyfin.desktop.resources.server_network_save
import dev.jdtech.jellyfin.desktop.resources.server_network_status_checking
import dev.jdtech.jellyfin.desktop.resources.server_network_status_reachable
import dev.jdtech.jellyfin.desktop.resources.server_network_status_unreachable
import dev.jdtech.jellyfin.desktop.resources.server_network_test
import dev.jdtech.jellyfin.desktop.resources.server_network_title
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
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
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
            AsyncImage(
                model = splashscreenUrl,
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

        // Subtle Findroid logo watermark bottom-right
        Image(
            painter = painterResource(Res.drawable.ic_logo),
            contentDescription = null,
            modifier = Modifier.align(Alignment.BottomEnd).padding(28.dp).size(56.dp).alpha(0.75f),
        )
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
        onAction = viewModel::onAction,
        onBack = onBack,
    )
}

@Composable
private fun DesktopServerAddressesContent(
    state: SettingsServerNetworkState,
    onAction: (SettingsServerNetworkAction) -> Unit,
    onBack: () -> Unit,
) {
    var localDraft by
        remember(state.localAddress?.address) {
            mutableStateOf(state.localAddress?.address.orEmpty())
        }
    var newExternal by remember { mutableStateOf("") }

    SetupCardContainer(
        title = state.serverName.ifBlank { stringResource(Res.string.server_network_title) },
        onBack = onBack,
    ) {
        // Auto-switch toggle
        Surface(
            shape = CentralShapes.GroupSingle,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = stringResource(Res.string.server_network_auto_switch),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = stringResource(Res.string.server_network_auto_switch_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = state.autoSwitchEnabled,
                    onCheckedChange = {
                        onAction(SettingsServerNetworkAction.ToggleAutoSwitch(it))
                    },
                )
            }
        }

        // Local LAN endpoint section
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.server_network_local_section),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                state.localAddress?.let { local ->
                    EndpointStatusChip(
                        status = state.statuses[local.id] ?: EndpointCheckStatus.UNKNOWN,
                        isActive = local.id == state.currentAddressId,
                    )
                }
            }
            OutlinedTextField(
                value = localDraft,
                onValueChange = { localDraft = it },
                placeholder = { Text(stringResource(Res.string.server_network_local_hint)) },
                singleLine = true,
                keyboardOptions =
                    KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        onAction(SettingsServerNetworkAction.SaveLocalEndpoint(localDraft.trim()))
                    },
                    enabled = localDraft.isNotBlank(),
                    shape = CircleShape,
                ) {
                    Text(stringResource(Res.string.server_network_save))
                }
                state.localAddress?.let { local ->
                    TextButton(
                        onClick = { onAction(SettingsServerNetworkAction.ProbeSingle(local.id)) },
                    ) {
                        Text(stringResource(Res.string.server_network_test))
                    }
                    TextButton(
                        onClick = {
                            localDraft = ""
                            onAction(SettingsServerNetworkAction.ClearLocalEndpoint)
                        },
                    ) {
                        Text(stringResource(Res.string.server_network_clear))
                    }
                }
            }
        }

        // External endpoints section
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.server_network_external_section),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                TextButton(
                    onClick = { onAction(SettingsServerNetworkAction.RefreshAll) },
                ) {
                    Text(stringResource(Res.string.server_network_refresh_all))
                }
            }
            if (state.externalAddresses.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    state.externalAddresses.forEachIndexed { index, addr ->
                        Surface(
                            onClick = {
                                onAction(SettingsServerNetworkAction.SelectManualEndpoint(addr.id))
                            },
                            shape =
                                CentralShapes.getGroupShape(index, state.externalAddresses.size),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = addr.address,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                    )
                                    EndpointStatusChip(
                                        status =
                                            state.statuses[addr.id] ?: EndpointCheckStatus.UNKNOWN,
                                        isActive = addr.id == state.currentAddressId,
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconButton(
                                        onClick = {
                                            onAction(
                                                SettingsServerNetworkAction
                                                    .ReorderExternalEndpoints(index, index - 1),
                                            )
                                        },
                                        enabled = index > 0,
                                        modifier = Modifier.size(32.dp),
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
                                                SettingsServerNetworkAction
                                                    .ReorderExternalEndpoints(index, index + 1),
                                            )
                                        },
                                        enabled = index < state.externalAddresses.lastIndex,
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            painter = painterResource(Res.drawable.ic_arrow_down),
                                            contentDescription =
                                                stringResource(Res.string.server_network_move_down),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            onAction(
                                                SettingsServerNetworkAction.ProbeSingle(addr.id),
                                            )
                                        },
                                    ) {
                                        Text(stringResource(Res.string.server_network_test))
                                    }
                                    Spacer(modifier = Modifier.weight(1f))
                                    IconButton(
                                        onClick = {
                                            onAction(
                                                SettingsServerNetworkAction.DeleteExternalEndpoint(
                                                    addr.id,
                                                ),
                                            )
                                        },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            painter = painterResource(Res.drawable.ic_trash),
                                            contentDescription =
                                                stringResource(Res.string.setup_remove),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            OutlinedTextField(
                value = newExternal,
                onValueChange = { newExternal = it },
                leadingIcon = {
                    Icon(
                        painter = painterResource(Res.drawable.ic_server),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                label = { Text(stringResource(Res.string.server_network_add_external)) },
                placeholder = { Text(stringResource(Res.string.setup_server_address_hint)) },
                singleLine = true,
                keyboardOptions =
                    KeyboardOptions(
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done,
                    ),
                keyboardActions =
                    KeyboardActions(
                        onDone = {
                            if (newExternal.isNotBlank()) {
                                onAction(
                                    SettingsServerNetworkAction.AddExternalEndpoint(
                                        newExternal.trim(),
                                    ),
                                )
                                newExternal = ""
                            }
                        },
                    ),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    onAction(SettingsServerNetworkAction.AddExternalEndpoint(newExternal.trim()))
                    newExternal = ""
                },
                enabled = newExternal.isNotBlank(),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(46.dp),
            ) {
                Text(stringResource(Res.string.server_network_add_external))
            }
        }
    }
}

@Composable
private fun EndpointStatusChip(
    status: EndpointCheckStatus,
    isActive: Boolean,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isActive) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Text(
                    text = stringResource(Res.string.server_network_active_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        when (status) {
            EndpointCheckStatus.REACHABLE ->
                Text(
                    text = stringResource(Res.string.server_network_status_reachable),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            EndpointCheckStatus.UNREACHABLE ->
                Text(
                    text = stringResource(Res.string.server_network_status_unreachable),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            EndpointCheckStatus.CHECKING ->
                Text(
                    text = stringResource(Res.string.server_network_status_checking),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            EndpointCheckStatus.UNKNOWN -> Unit
        }
    }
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
    SharedFindroidTheme(darkTheme = true) {
        DesktopServerAddressesContent(
            state =
                SettingsServerNetworkState(
                    serverId = "s1",
                    serverName = "Home Jellyfin",
                    autoSwitchEnabled = true,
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
                            ),
                        ),
                    statuses =
                        mapOf(
                            localId to EndpointCheckStatus.REACHABLE,
                            extId to EndpointCheckStatus.UNREACHABLE,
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
