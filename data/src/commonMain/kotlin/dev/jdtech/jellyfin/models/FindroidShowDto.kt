package dev.jdtech.jellyfin.models

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import kotlin.uuid.Uuid
import kotlinx.datetime.LocalDateTime

@Entity(tableName = "shows")
data class FindroidShowDto(
    @PrimaryKey val id: Uuid,
    val serverId: String?,
    val name: String,
    val originalTitle: String?,
    val overview: String,
    val runtimeTicks: Long,
    val communityRating: Float?,
    val officialRating: String?,
    val status: String,
    val productionYear: Int?,
    val endDate: LocalDateTime?,
    val primaryBlurHash: String?,
    val backdropBlurHash: String?,
    val logoBlurHash: String?,
    val showPrimaryBlurHash: String?,
    val showBackdropBlurHash: String?,
    val showLogoBlurHash: String?,
)

fun FindroidShow.toFindroidShowDto(serverId: String? = null): FindroidShowDto {
    return FindroidShowDto(
        id = id,
        serverId = serverId,
        name = name,
        originalTitle = originalTitle,
        overview = overview,
        runtimeTicks = runtimeTicks,
        communityRating = communityRating,
        officialRating = officialRating,
        status = status,
        productionYear = productionYear,
        endDate = endDate,
        primaryBlurHash = images.primary?.blurHash,
        backdropBlurHash = images.backdrop?.blurHash,
        logoBlurHash = images.logo?.blurHash,
        showPrimaryBlurHash = images.showPrimary?.blurHash,
        showBackdropBlurHash = images.showBackdrop?.blurHash,
        showLogoBlurHash = images.showLogo?.blurHash,
    )
}
