package dev.jdtech.jellyfin.desktop.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.ic_arrow_left
import dev.jdtech.jellyfin.desktop.resources.ic_logo
import dev.jdtech.jellyfin.desktop.resources.ic_plus
import dev.jdtech.jellyfin.desktop.resources.ic_server
import dev.jdtech.jellyfin.desktop.resources.ic_trash
import dev.jdtech.jellyfin.desktop.resources.setup_add_server
import dev.jdtech.jellyfin.desktop.resources.setup_add_user
import dev.jdtech.jellyfin.desktop.resources.setup_addresses_title
import dev.jdtech.jellyfin.desktop.resources.setup_back
import dev.jdtech.jellyfin.desktop.resources.setup_connect
import dev.jdtech.jellyfin.desktop.resources.setup_login_title
import dev.jdtech.jellyfin.desktop.resources.setup_password_label
import dev.jdtech.jellyfin.desktop.resources.setup_quick_connect_hint
import dev.jdtech.jellyfin.desktop.resources.setup_remove
import dev.jdtech.jellyfin.desktop.resources.setup_server_address_hint
import dev.jdtech.jellyfin.desktop.resources.setup_server_address_label
import dev.jdtech.jellyfin.desktop.resources.setup_servers_title
import dev.jdtech.jellyfin.desktop.resources.setup_sign_in
import dev.jdtech.jellyfin.desktop.resources.setup_username_label
import dev.jdtech.jellyfin.desktop.resources.setup_users_title
import dev.jdtech.jellyfin.desktop.resources.setup_welcome_subtitle
import dev.jdtech.jellyfin.desktop.resources.setup_welcome_title
import dev.jdtech.jellyfin.models.asString
import dev.jdtech.jellyfin.setup.presentation.addresses.ServerAddressesAction
import dev.jdtech.jellyfin.setup.presentation.addresses.ServerAddressesViewModel
import dev.jdtech.jellyfin.setup.presentation.addserver.AddServerAction
import dev.jdtech.jellyfin.setup.presentation.addserver.AddServerEvent
import dev.jdtech.jellyfin.setup.presentation.addserver.AddServerViewModel
import dev.jdtech.jellyfin.setup.presentation.login.LoginAction
import dev.jdtech.jellyfin.setup.presentation.login.LoginEvent
import dev.jdtech.jellyfin.setup.presentation.login.LoginViewModel
import dev.jdtech.jellyfin.setup.presentation.servers.ServersAction
import dev.jdtech.jellyfin.setup.presentation.servers.ServersEvent
import dev.jdtech.jellyfin.setup.presentation.servers.ServersViewModel
import dev.jdtech.jellyfin.setup.presentation.users.UsersAction
import dev.jdtech.jellyfin.setup.presentation.users.UsersEvent
import dev.jdtech.jellyfin.setup.presentation.users.UsersViewModel
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.viewmodel.koinViewModel

@Composable
private fun SetupCardContainer(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 4.dp,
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
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Icon(
                        painter = painterResource(Res.drawable.ic_logo),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp),
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    if (onBack != null) Spacer(modifier = Modifier.size(48.dp))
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
            label = { Text(stringResource(Res.string.setup_server_address_label)) },
            placeholder = { Text(stringResource(Res.string.setup_server_address_hint)) },
            singleLine = true,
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
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Text(stringResource(Res.string.setup_connect))
            }
        }
        if (discoveredNames.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            discoveredNames.forEach { (name, url) ->
                Surface(
                    onClick = {
                        onAddressChange(url)
                        onConnect(url)
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_server),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                url,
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

@Composable
fun DesktopLoginScreen(
    onSuccess: () -> Unit,
    onChangeServer: () -> Unit,
    onBack: (() -> Unit)? = null,
    viewModel: LoginViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsState()
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        viewModel.loadServer()
        viewModel.loadQuickConnectEnabled()
        viewModel.loadDisclaimer()
        viewModel.events.collect { event ->
            if (event is LoginEvent.Success) onSuccess()
        }
    }

    SetupCardContainer(
        title = state.serverName ?: stringResource(Res.string.setup_login_title),
        subtitle = state.disclaimer?.takeIf { it.isNotBlank() },
        onBack = onBack,
    ) {
        OutlinedTextField(
            value = username,
            onValueChange = { username = it },
            label = { Text(stringResource(Res.string.setup_username_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text(stringResource(Res.string.setup_password_label)) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        state.error?.asString()?.let { err ->
            Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Button(
            onClick = { viewModel.onAction(LoginAction.OnLoginClick(username.trim(), password)) },
            enabled = username.isNotBlank() && !state.isLoading,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().height(46.dp),
        ) {
            if (state.isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Text(stringResource(Res.string.setup_sign_in))
            }
        }
        if (state.quickConnectEnabled) {
            OutlinedButton(
                onClick = { viewModel.onAction(LoginAction.OnQuickConnectClick) },
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    state.quickConnectCode?.let {
                        "${stringResource(Res.string.setup_quick_connect_hint)} $it"
                    } ?: stringResource(Res.string.setup_quick_connect_hint).trimEnd(':'),
                )
            }
        }
        TextButton(onClick = onChangeServer) {
            Text(stringResource(Res.string.setup_servers_title))
        }
    }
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
    SetupCardContainer(
        title = stringResource(Res.string.setup_servers_title),
        onBack = onBack,
    ) {
        state.servers.forEach { serverWithAddresses ->
            Surface(
                onClick = {
                    viewModel.onAction(ServersAction.OnServerClick(serverWithAddresses.server.id))
                },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier =
                            Modifier.weight(1f).clickable {
                                viewModel.onAction(
                                    ServersAction.OnServerClick(serverWithAddresses.server.id),
                                )
                            },
                    ) {
                        Text(
                            serverWithAddresses.server.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        serverWithAddresses.addresses.firstOrNull()?.address?.let { url ->
                            Text(
                                url,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row {
                        TextButton(onClick = { onManageAddresses(serverWithAddresses.server.id) }) {
                            Text(stringResource(Res.string.setup_addresses_title))
                        }
                        IconButton(
                            onClick = {
                                viewModel.onAction(
                                    ServersAction.DeleteServer(serverWithAddresses.server.id),
                                )
                            },
                        ) {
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
        Button(
            onClick = onAddServer,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth(),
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
    viewModel: ServerAddressesViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsState()
    var newAddress by remember { mutableStateOf("") }
    LaunchedEffect(serverId) { viewModel.loadAddresses(serverId) }
    SetupCardContainer(
        title = stringResource(Res.string.setup_addresses_title),
        onBack = onBack,
    ) {
        state.addresses.forEach { addr ->
            Surface(
                onClick = { viewModel.onAction(ServerAddressesAction.OnServerClick(addr.id)) },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(addr.address, modifier = Modifier.weight(1f))
                    IconButton(onClick = { viewModel.deleteAddress(addr.id) }) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_trash),
                            contentDescription = stringResource(Res.string.setup_remove),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        OutlinedTextField(
            value = newAddress,
            onValueChange = { newAddress = it },
            label = { Text(stringResource(Res.string.setup_server_address_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                viewModel.addAddress(newAddress.trim())
                newAddress = ""
            },
            enabled = newAddress.isNotBlank(),
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(Res.string.setup_add_server))
        }
    }
}

@Composable
fun DesktopUsersScreen(
    onNavigateHome: () -> Unit,
    onAddUser: () -> Unit,
    onChangeServer: () -> Unit,
    onBack: (() -> Unit)? = null,
    viewModel: UsersViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(Unit) {
        viewModel.loadUsers(includePublicUsers = true)
        viewModel.events.collect { event ->
            if (event is UsersEvent.NavigateToHome) onNavigateHome()
        }
    }
    SetupCardContainer(
        title = stringResource(Res.string.setup_users_title),
        onBack = onBack,
    ) {
        state.users.forEach { user ->
            Surface(
                onClick = { viewModel.onAction(UsersAction.OnUserClick(user.id)) },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    UserAvatar(name = user.name, size = 40.dp, isLocked = user.isLocked)
                    Text(
                        user.name,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { viewModel.onAction(UsersAction.OnDeleteUser(user.id)) },
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_trash),
                            contentDescription = stringResource(Res.string.setup_remove),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        Button(onClick = onAddUser, shape = CircleShape, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.setup_add_user))
        }
        TextButton(onClick = onChangeServer) {
            Text(stringResource(Res.string.setup_servers_title))
        }
    }
}

@Preview
@Composable
private fun DesktopAddServerPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface {
            DesktopAddServerContent(
                address = "",
                onAddressChange = {},
                isLoading = false,
                errorText = null,
                discoveredNames = listOf("Home Jellyfin" to "http://192.168.1.10:8096"),
                onConnect = {},
                onBack = null,
            )
        }
    }
}
