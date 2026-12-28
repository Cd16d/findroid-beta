package dev.jdtech.jellyfin.models

import android.content.Context
import java.io.File
import kotlin.math.roundToInt

fun User.getProfileImageModel(context: Context, baseUrl: String): Any? {
    val fileName = if (primaryImageTag != null) "primary_$primaryImageTag" else "primary"
    val localFile = File(context.filesDir, "images/users/$id/$fileName")
    return if (localFile.exists() && localFile.length() > 0L) {
        localFile
    } else if (baseUrl.isNotEmpty()) {
        val px = (56f * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(112)
        getProfileImageUrl(baseUrl, px)
    } else null
}
