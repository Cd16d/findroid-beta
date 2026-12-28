package dev.jdtech.jellyfin.desktop.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.PaletteGreen
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.about
import dev.jdtech.jellyfin.desktop.resources.account_footer
import dev.jdtech.jellyfin.desktop.resources.account_locked
import dev.jdtech.jellyfin.desktop.resources.add_account
import dev.jdtech.jellyfin.desktop.resources.close_menu
import dev.jdtech.jellyfin.desktop.resources.github
import dev.jdtech.jellyfin.desktop.resources.hi_user
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_down
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_up
import dev.jdtech.jellyfin.desktop.resources.ic_coffee
import dev.jdtech.jellyfin.desktop.resources.ic_external_link
import dev.jdtech.jellyfin.desktop.resources.ic_github
import dev.jdtech.jellyfin.desktop.resources.ic_info
import dev.jdtech.jellyfin.desktop.resources.ic_lock
import dev.jdtech.jellyfin.desktop.resources.ic_plus
import dev.jdtech.jellyfin.desktop.resources.ic_quick_connect_code
import dev.jdtech.jellyfin.desktop.resources.ic_user_settings
import dev.jdtech.jellyfin.desktop.resources.ic_x
import dev.jdtech.jellyfin.desktop.resources.manage_account
import dev.jdtech.jellyfin.desktop.resources.manage_accounts
import dev.jdtech.jellyfin.desktop.resources.offline_mode
import dev.jdtech.jellyfin.desktop.resources.quick_connect
import dev.jdtech.jellyfin.desktop.resources.quick_connect_authenticate
import dev.jdtech.jellyfin.desktop.resources.quick_connect_authenticated
import dev.jdtech.jellyfin.desktop.resources.quick_connect_error
import dev.jdtech.jellyfin.desktop.resources.quick_connect_prompt
import dev.jdtech.jellyfin.desktop.resources.sponsor_project
import dev.jdtech.jellyfin.desktop.resources.support_kofi
import dev.jdtech.jellyfin.desktop.resources.switch_account
import dev.jdtech.jellyfin.desktop.resources.user_default
import dev.jdtech.jellyfin.desktop.resources.view_source_code
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.models.getProfileImageUrl
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.Uuid
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

/**
 * Compact desktop counterpart of Android tablet `AccountMenu`: `368.dp`,
 * `RoundedCornerShape(24.dp)`, `primaryContainer` surface, positioned cleanly past the left sidebar
 * rail over a dimmed scrim.
 */
@Composable
fun DesktopAccountMenuOverlay(
    isOpen: Boolean,
    userName: String,
    userImageUrl: Any?,
    otherUsers: List<User>,
    isAccountListExpanded: Boolean,
    baseUrl: String,
    isOffline: Boolean,
    isQuickConnectLoading: Boolean,
    quickConnectSuccess: Boolean?,
    onClose: () -> Unit,
    onToggleAccountList: () -> Unit,
    onSwitchUser: (User) -> Unit,
    onAddUser: () -> Unit,
    onManageAccounts: () -> Unit,
    onManageAccount: () -> Unit,
    onQuickConnectSubmit: (String) -> Unit,
    onClearQuickConnect: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
    sidebarWidth: Dp = 72.dp,
    versionName: String = "1.2.1",
    versionCode: Int = 35,
) {
    var showQuickConnectDialog by remember { mutableStateOf(false) }

    LaunchedEffect(quickConnectSuccess) {
        if (quickConnectSuccess == true && showQuickConnectDialog) {
            delay(1200.milliseconds)
            showQuickConnectDialog = false
            onClearQuickConnect()
        }
    }

    AnimatedVisibility(
        visible = isOpen,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize().zIndex(100f),
    ) {
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClose,
                    ),
            contentAlignment = Alignment.BottomStart,
        ) {
            Surface(
                modifier =
                    Modifier.padding(start = sidebarWidth + 14.dp, bottom = 16.dp, top = 56.dp)
                        .width(368.dp)
                        .wrapContentHeight()
                        .heightIn(max = 640.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                tonalElevation = 6.dp,
                shadowElevation = 12.dp,
            ) {
                DesktopAccountMenuContent(
                    userName = userName.ifBlank { stringResource(Res.string.user_default) },
                    userImageUrl = userImageUrl,
                    otherUsers = otherUsers,
                    isAccountListExpanded = isAccountListExpanded,
                    baseUrl = baseUrl,
                    isOffline = isOffline,
                    versionName = versionName,
                    versionCode = versionCode,
                    onClose = onClose,
                    onToggleAccountList = onToggleAccountList,
                    onSwitchUser = onSwitchUser,
                    onAddUser = {
                        onClose()
                        onAddUser()
                    },
                    onManageAccounts = {
                        onClose()
                        onManageAccounts()
                    },
                    onManageAccount = {
                        onClose()
                        onManageAccount()
                    },
                    onOpenQuickConnect = { showQuickConnectDialog = true },
                    onOpenAbout = {
                        onClose()
                        onOpenAbout()
                    },
                    onOpenGithub = { onOpenUrl("https://github.com/Cd16d/findroid") },
                    onOpenKofi = { onOpenUrl("https://ko-fi.com/jarnedemeulemeester") },
                )
            }
        }
    }

    if (showQuickConnectDialog) {
        var code by remember { mutableStateOf("") }
        Dialog(
            onDismissRequest = {
                showQuickConnectDialog = false
                onClearQuickConnect()
            },
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 12.dp,
                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            ) {
                DesktopQuickConnectCodeInput(
                    code = code,
                    onCodeChange = {
                        code = it
                        if (quickConnectSuccess != null) onClearQuickConnect()
                    },
                    onSubmit = {
                        if (
                            code.length == 6 &&
                                !isQuickConnectLoading &&
                                quickConnectSuccess != true
                        ) {
                            onQuickConnectSubmit(code)
                        }
                    },
                    isLoading = isQuickConnectLoading,
                    isError = quickConnectSuccess == false,
                    isSuccess = quickConnectSuccess == true,
                )
            }
        }
    }
}

/**
 * Desktop Quick Connect 6-digit input dialog content matching Android's `QuickConnectCodeInput`:
 * digit boxes, animated error shake, staggered wave bounce on success, and full-width pill button.
 */
@Composable
fun DesktopQuickConnectCodeInput(
    code: String,
    onCodeChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    isError: Boolean = false,
    isSuccess: Boolean = false,
) {
    val isComplete = code.length == 6

    val textFieldState = rememberTextFieldState(initialText = code)
    val currentCode by rememberUpdatedState(code)
    val currentOnCodeChange by rememberUpdatedState(onCodeChange)

    LaunchedEffect(code) {
        if (textFieldState.text.toString() != code) {
            textFieldState.setTextAndPlaceCursorAtEnd(code)
        }
    }

    LaunchedEffect(textFieldState) {
        snapshotFlow { textFieldState.text.toString() }
            .collect { newCode ->
                if (newCode != currentCode) {
                    currentOnCodeChange(newCode)
                }
            }
    }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(200.milliseconds)
        focusRequester.requestFocus()
    }

    val shake = remember { Animatable(0f) }
    LaunchedEffect(isError) {
        if (isError) {
            repeat(4) {
                shake.animateTo(10f, tween(50))
                shake.animateTo(-10f, tween(50))
            }
            shake.animateTo(0f, tween(50))
        }
    }

    val waveOffsets = remember { List(6) { Animatable(0f) } }
    val waveScales = remember { List(6) { Animatable(1f) } }
    LaunchedEffect(isSuccess) {
        if (isSuccess) {
            waveOffsets.forEachIndexed { index, animatable ->
                launch {
                    delay((index * 100).milliseconds)
                    launch {
                        waveScales[index].animateTo(1.2f, tween(200, easing = FastOutSlowInEasing))
                        waveScales[index].animateTo(1f, tween(200, easing = FastOutSlowInEasing))
                    }
                    animatable.animateTo(-20f, tween(200, easing = FastOutSlowInEasing))
                    animatable.animateTo(0f, tween(200, easing = FastOutSlowInEasing))
                }
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(Res.string.quick_connect),
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(Res.string.quick_connect_prompt),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(24.dp))

        BasicTextField(
            state = textFieldState,
            inputTransformation =
                InputTransformation {
                    if (length > 6 || !asCharSequence().all { it.isDigit() }) {
                        revertAllChanges()
                    }
                },
            keyboardOptions =
                KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
            onKeyboardAction = { onSubmit() },
            lineLimits = TextFieldLineLimits.SingleLine,
            modifier =
                Modifier.focusRequester(focusRequester).offset {
                    IntOffset(shake.value.roundToInt(), 0)
                },
            decorator = { innerTextField ->
                Box {
                    Box(modifier = Modifier.size(0.dp).alpha(0f)) { innerTextField() }
                    Row(
                        modifier =
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { focusRequester.requestFocus() },
                            ),
                        horizontalArrangement =
                            Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        repeat(6) { index ->
                            val char = code.getOrNull(index)
                            val isFocused = index == code.length

                            val targetBackgroundColor =
                                when {
                                    isSuccess -> PaletteGreen.copy(alpha = 0.2f)
                                    isError -> MaterialTheme.colorScheme.errorContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                }
                            val backgroundColor by
                                animateColorAsState(
                                    targetBackgroundColor,
                                    label = "desktopQuickConnectBg",
                                )

                            val targetTextColor =
                                when {
                                    isSuccess && char != null -> PaletteGreen
                                    isError && char != null -> MaterialTheme.colorScheme.error
                                    char != null -> MaterialTheme.colorScheme.onSurface
                                    else ->
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                            alpha = 0.4f,
                                        )
                                }
                            val textColor by
                                animateColorAsState(
                                    targetTextColor,
                                    label = "desktopQuickConnectText",
                                )

                            Box(
                                modifier =
                                    Modifier.size(width = 40.dp, height = 56.dp)
                                        .graphicsLayer {
                                            translationY = waveOffsets[index].value.dp.toPx()
                                            scaleX = waveScales[index].value
                                            scaleY = waveScales[index].value
                                        }
                                        .background(backgroundColor, MaterialTheme.shapes.small)
                                        .border(
                                            width = 2.dp,
                                            color =
                                                if (isFocused) MaterialTheme.colorScheme.primary
                                                else Color.Transparent,
                                            shape = MaterialTheme.shapes.small,
                                        ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = char?.toString() ?: "-",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = textColor,
                                )
                            }
                        }
                    }
                }
            },
        )

        if (isError) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(Res.string.quick_connect_error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(modifier = Modifier.height(28.dp))

        Box(modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onSubmit,
                enabled = isComplete && !isLoading && !isSuccess,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
            ) {
                Text(
                    text =
                        stringResource(
                            if (isSuccess) Res.string.quick_connect_authenticated
                            else Res.string.quick_connect_authenticate,
                        ),
                )
            }
            if (isLoading) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(20.dp).align(Alignment.CenterStart).offset(x = 16.dp),
                )
            }
        }
    }
}

@Preview
@Composable
private fun DesktopQuickConnectEmptyPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            DesktopQuickConnectCodeInput(code = "", onCodeChange = {}, onSubmit = {})
        }
    }
}

@Preview
@Composable
private fun DesktopQuickConnectFilledPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            DesktopQuickConnectCodeInput(code = "123456", onCodeChange = {}, onSubmit = {})
        }
    }
}

@Preview
@Composable
private fun DesktopQuickConnectLoadingPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            DesktopQuickConnectCodeInput(
                code = "123456",
                onCodeChange = {},
                onSubmit = {},
                isLoading = true,
            )
        }
    }
}

@Preview
@Composable
private fun DesktopQuickConnectErrorPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            DesktopQuickConnectCodeInput(
                code = "123456",
                onCodeChange = {},
                onSubmit = {},
                isError = true,
            )
        }
    }
}

@Preview
@Composable
private fun DesktopQuickConnectSuccessPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            DesktopQuickConnectCodeInput(
                code = "123456",
                onCodeChange = {},
                onSubmit = {},
                isSuccess = true,
            )
        }
    }
}

@Composable
fun DesktopAccountMenuContent(
    userName: String,
    userImageUrl: Any?,
    otherUsers: List<User>,
    isAccountListExpanded: Boolean,
    baseUrl: String,
    isOffline: Boolean,
    onClose: () -> Unit,
    onToggleAccountList: () -> Unit,
    onSwitchUser: (User) -> Unit,
    onAddUser: () -> Unit,
    onManageAccounts: () -> Unit,
    onManageAccount: () -> Unit,
    onOpenQuickConnect: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenGithub: () -> Unit,
    onOpenKofi: () -> Unit,
    modifier: Modifier = Modifier,
    versionName: String = "1.2.1",
    versionCode: Int = 35,
) {
    val scrollState = rememberScrollState()
    val showHeaderBackground by remember { derivedStateOf { scrollState.value > 10 } }
    val headerElevation by
        animateDpAsState(
            targetValue = if (showHeaderBackground) 8.dp else 0.dp,
            animationSpec = tween(durationMillis = 300),
            label = "accountMenuHeaderElevation",
        )

    Box(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier.fillMaxWidth().verticalScroll(scrollState).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(52.dp))

            // Profile section
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                UserAvatar(name = userName, imageUrl = userImageUrl, size = 76.dp)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(Res.string.hi_user, userName),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onManageAccount,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                    modifier = Modifier.height(36.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.manage_account),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Change account section matching AccountMenuChangeAccountSection
            DesktopChangeAccountSection(
                otherUsers = otherUsers,
                isExpanded = isAccountListExpanded,
                baseUrl = baseUrl,
                onToggleExpand = onToggleAccountList,
                onUserClick = onSwitchUser,
                onAddUserClick = onAddUser,
                onManageAccountsClick = onManageAccounts,
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Separate M3 Expressive blocks matching AccountMenuItemsList
            DesktopAccountMenuItemsList(
                isOffline = isOffline,
                onOpenQuickConnect = onOpenQuickConnect,
                onOpenAbout = onOpenAbout,
                onOpenGithub = onOpenGithub,
                onOpenKofi = onOpenKofi,
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Footer matching AccountMenuFooter
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.account_footer),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = "•",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = "$versionName ($versionCode)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }

        val offlineBadge: @Composable () -> Unit = {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ) {
                Text(
                    text = stringResource(Res.string.offline_mode),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        // Fixed header
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(52.dp)
                    .then(
                        if (showHeaderBackground) {
                            Modifier.shadow(elevation = headerElevation)
                                .background(color = MaterialTheme.colorScheme.surfaceVariant)
                        } else {
                            Modifier
                        },
                    ),
        ) {
            if (showHeaderBackground) {
                Row(
                    modifier =
                        Modifier.align(Alignment.CenterStart).padding(start = 16.dp, end = 52.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    UserAvatar(name = userName, imageUrl = userImageUrl, size = 28.dp)
                    Text(
                        text = userName,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isOffline) {
                        offlineBadge()
                    }
                }
            } else if (isOffline) {
                Box(modifier = Modifier.align(Alignment.Center).padding(horizontal = 52.dp)) {
                    offlineBadge()
                }
            }

            Surface(
                shape = CircleShape,
                color =
                    if (showHeaderBackground) MaterialTheme.colorScheme.surfaceVariant
                    else MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp),
            ) {
                IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_x),
                        contentDescription = stringResource(Res.string.close_menu),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopAccountMenuRow(
    headline: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    headlineColor: Color = MaterialTheme.colorScheme.onSurface,
    supportingColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (leading != null) {
            leading()
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = headline,
                style = MaterialTheme.typography.bodyMedium,
                color = headlineColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (supporting != null) {
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.labelSmall,
                    color = supportingColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
private fun DesktopChangeAccountSection(
    otherUsers: List<User>,
    isExpanded: Boolean,
    baseUrl: String,
    onToggleExpand: () -> Unit,
    onUserClick: (User) -> Unit,
    onAddUserClick: () -> Unit,
    onManageAccountsClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Surface(
            onClick = onToggleExpand,
            shape = if (isExpanded) CentralShapes.GroupTop else CentralShapes.GroupSingle,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            DesktopAccountMenuRow(
                headline = stringResource(Res.string.switch_account),
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!isExpanded) {
                            otherUsers.take(2).forEachIndexed { index, user ->
                                UserAvatar(
                                    name = user.name,
                                    imageUrl = user.getProfileImageUrl(baseUrl),
                                    size = 20.dp,
                                )
                                if (index == 0 && otherUsers.size > 1) {
                                    Spacer(Modifier.width(4.dp))
                                }
                            }
                            if (otherUsers.size > 2) {
                                Spacer(Modifier.width(4.dp))
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.height(20.dp).wrapContentWidth(),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier =
                                            Modifier.widthIn(min = 20.dp)
                                                .padding(horizontal = 4.dp),
                                    ) {
                                        Text(
                                            text = "+${otherUsers.size - 2}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(24.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter =
                                        painterResource(
                                            if (isExpanded) Res.drawable.ic_chevron_up
                                            else Res.drawable.ic_chevron_down,
                                        ),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                },
            )
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column {
                otherUsers.forEach { user ->
                    Spacer(Modifier.height(2.dp))
                    Surface(
                        onClick = { onUserClick(user) },
                        shape = CentralShapes.GroupMiddle,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        DesktopAccountMenuRow(
                            headline = user.name,
                            leading = {
                                UserAvatar(
                                    name = user.name,
                                    imageUrl = user.getProfileImageUrl(baseUrl),
                                    size = 26.dp,
                                )
                            },
                            trailing =
                                if (user.isLocked) {
                                    {
                                        Icon(
                                            painter = painterResource(Res.drawable.ic_lock),
                                            contentDescription =
                                                stringResource(Res.string.account_locked),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                } else {
                                    null
                                },
                        )
                    }
                }

                // Add user
                Spacer(Modifier.height(2.dp))
                Surface(
                    onClick = onAddUserClick,
                    shape = CentralShapes.GroupMiddle,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    DesktopAccountMenuRow(
                        headline = stringResource(Res.string.add_account),
                        leading = {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(24.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(Res.drawable.ic_plus),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        },
                    )
                }

                // Manage accounts
                Spacer(Modifier.height(2.dp))
                Surface(
                    onClick = onManageAccountsClick,
                    shape = CentralShapes.GroupBottom,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    DesktopAccountMenuRow(
                        headline = stringResource(Res.string.manage_accounts),
                        leading = {
                            Icon(
                                painter = painterResource(Res.drawable.ic_user_settings),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopAccountMenuItemsList(
    isOffline: Boolean,
    onOpenQuickConnect: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenGithub: () -> Unit,
    onOpenKofi: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        val disabledColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)

        // Block 1: Quick Connect
        Surface(
            onClick = onOpenQuickConnect,
            enabled = !isOffline,
            shape = CentralShapes.GroupSingle,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            DesktopAccountMenuRow(
                headline = stringResource(Res.string.quick_connect),
                headlineColor =
                    if (isOffline) disabledColor else MaterialTheme.colorScheme.onSurface,
                leading = {
                    Icon(
                        painter = painterResource(Res.drawable.ic_quick_connect_code),
                        contentDescription = null,
                        tint =
                            if (isOffline) disabledColor
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                },
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Block 2: About + GitHub + Ko-fi
        Column {
            Surface(
                onClick = onOpenAbout,
                shape = CentralShapes.GroupTop,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                DesktopAccountMenuRow(
                    headline = stringResource(Res.string.about),
                    leading = {
                        Icon(
                            painter = painterResource(Res.drawable.ic_info),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                )
            }
            Spacer(Modifier.height(2.dp))
            Surface(
                onClick = onOpenGithub,
                shape = CentralShapes.GroupMiddle,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                DesktopAccountMenuRow(
                    headline = stringResource(Res.string.github),
                    supporting = stringResource(Res.string.view_source_code),
                    leading = {
                        Icon(
                            painter = painterResource(Res.drawable.ic_github),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    trailing = {
                        Icon(
                            painter = painterResource(Res.drawable.ic_external_link),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
            }
            Spacer(Modifier.height(2.dp))
            Surface(
                onClick = onOpenKofi,
                shape = CentralShapes.GroupBottom,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                DesktopAccountMenuRow(
                    headline = stringResource(Res.string.support_kofi),
                    supporting = stringResource(Res.string.sponsor_project),
                    leading = {
                        Icon(
                            painter = painterResource(Res.drawable.ic_coffee),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    trailing = {
                        Icon(
                            painter = painterResource(Res.drawable.ic_external_link),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
            }
        }
    }
}

private fun previewOtherUsers(): List<User> =
    listOf(
        User(
            id = Uuid.random(),
            name = "Alex",
            serverId = "s1",
            lockType = "PIN",
            lockHash = "x",
            lockSalt = "y",
        ),
        User(id = Uuid.random(), name = "Maya", serverId = "s1"),
        User(id = Uuid.random(), name = "Liam", serverId = "s1"),
    )

@Preview
@Composable
private fun DesktopAccountMenuCollapsedPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.width(368.dp),
        ) {
            DesktopAccountMenuContent(
                userName = "David",
                userImageUrl = null,
                otherUsers = previewOtherUsers(),
                isAccountListExpanded = false,
                baseUrl = "",
                isOffline = false,
                onClose = {},
                onToggleAccountList = {},
                onSwitchUser = {},
                onAddUser = {},
                onManageAccounts = {},
                onManageAccount = {},
                onOpenQuickConnect = {},
                onOpenAbout = {},
                onOpenGithub = {},
                onOpenKofi = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopAccountMenuExpandedPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.width(368.dp),
        ) {
            DesktopAccountMenuContent(
                userName = "David",
                userImageUrl = null,
                otherUsers = previewOtherUsers(),
                isAccountListExpanded = true,
                baseUrl = "",
                isOffline = false,
                onClose = {},
                onToggleAccountList = {},
                onSwitchUser = {},
                onAddUser = {},
                onManageAccounts = {},
                onManageAccount = {},
                onOpenQuickConnect = {},
                onOpenAbout = {},
                onOpenGithub = {},
                onOpenKofi = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopAccountMenuOfflinePreview() {
    SharedFindroidTheme(darkTheme = false) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.width(368.dp),
        ) {
            DesktopAccountMenuContent(
                userName = "David",
                userImageUrl = null,
                otherUsers = previewOtherUsers(),
                isAccountListExpanded = false,
                baseUrl = "",
                isOffline = true,
                onClose = {},
                onToggleAccountList = {},
                onSwitchUser = {},
                onAddUser = {},
                onManageAccounts = {},
                onManageAccount = {},
                onOpenQuickConnect = {},
                onOpenAbout = {},
                onOpenGithub = {},
                onOpenKofi = {},
            )
        }
    }
}
