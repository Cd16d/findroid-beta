package dev.jdtech.jellyfin.presentation.setup.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.dummy.dummyUser
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme

@Composable
fun UserItem(
    user: User,
    modifier: Modifier = Modifier,
    imageModel: Any? = null,
    isLocked: Boolean = false,
    onClick: (User) -> Unit = {},
    onLongClick: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier.width(120.dp)) {
        Surface(
            onClick = { onClick(user) },
            onLongClick = onLongClick,
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.12f),
            colors =
                ClickableSurfaceDefaults.colors(
                    containerColor = Color.Transparent,
                    focusedContainerColor = Color.Transparent,
                ),
            border =
                ClickableSurfaceDefaults.border(
                    border =
                        Border(
                            BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                            shape = CircleShape,
                        ),
                    focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = CircleShape),
                ),
            shape = ClickableSurfaceDefaults.shape(shape = CircleShape, focusedShape = CircleShape),
            modifier =
                Modifier.size(112.dp)
                    .then(
                        if (focusRequester != null) {
                            Modifier.focusRequester(focusRequester)
                        } else {
                            Modifier
                        },
                    ),
        ) {
            UserAvatar(
                name = user.name,
                imageUrl = imageModel,
                size = 112.dp,
                isLocked = isLocked,
                lockBadgeBorderColor = MaterialTheme.colorScheme.background,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = user.name,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Preview
@Composable
private fun UserItemPreview() {
    FindroidTheme { UserItem(user = dummyUser) }
}

@Preview
@Composable
private fun UserItemLockedPreview() {
    FindroidTheme { UserItem(user = dummyUser, isLocked = true) }
}
