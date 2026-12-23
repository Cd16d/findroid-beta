package dev.jdtech.jellyfin.utils

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.res.Resources
import android.util.Base64
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidUserView
import dev.jdtech.jellyfin.models.View
import dev.jdtech.jellyfin.models.toJavaLocalDateTime
import java.nio.charset.StandardCharsets
import java.text.DateFormat
import java.time.ZoneOffset
import java.util.Date
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.DateTime

fun FindroidUserView.toView(items: List<FindroidItem>): View {
    return View(
        id = Uuid.parse(id),
        name = name,
        items = items,
        type = collectionType,
    )
}

fun Resources.dip(px: Int) = (px * displayMetrics.density).toInt()

fun Activity.restart() {
    val intent = Intent(this, this::class.java)
    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
    startActivity(intent)
}

fun String.base64ToByteArray(): ByteArray {
    return Base64.decode(toByteArray(StandardCharsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP)
}

fun ByteArray.toBase64Str(): String {
    return Base64.encodeToString(this, Base64.URL_SAFE or Base64.NO_WRAP)
}

fun kotlinx.datetime.LocalDateTime.format(): String = this.toJavaLocalDateTime().format()

fun DateTime.format(): String {
    val instant = this.toInstant(ZoneOffset.UTC)
    val date = Date.from(instant)
    return DateFormat.getDateInstance(DateFormat.SHORT).format(date)
}

fun BroadcastReceiver.launchAsync(
    coroutineScope: CoroutineScope,
    block: suspend CoroutineScope.() -> Unit,
) {
    val pendingResult = goAsync()
    coroutineScope.launch(block = block).invokeOnCompletion { pendingResult.finish() }
}
