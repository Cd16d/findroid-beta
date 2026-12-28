package dev.jdtech.jellyfin.models

import kotlin.uuid.Uuid

data class FindroidImage(val uri: String?, val blurHash: String?)

data class FindroidImages(
    val primary: FindroidImage? = null,
    val backdrop: FindroidImage? = null,
    val logo: FindroidImage? = null,
    val showPrimary: FindroidImage? = null,
    val showBackdrop: FindroidImage? = null,
    val showLogo: FindroidImage? = null,
)

fun FindroidMovieDto.toLocalFindroidImages(itemId: Uuid): FindroidImages =
    FindroidImages(
        primary = primaryBlurHash?.let { FindroidImage("images/$itemId/primary", it) },
        backdrop = backdropBlurHash?.let { FindroidImage("images/$itemId/backdrop", it) },
        logo = logoBlurHash?.let { FindroidImage("images/$itemId/logo", it) },
    )

fun FindroidShowDto.toLocalFindroidImages(itemId: Uuid): FindroidImages =
    FindroidImages(
        primary = primaryBlurHash?.let { FindroidImage("images/$itemId/primary", it) },
        backdrop = backdropBlurHash?.let { FindroidImage("images/$itemId/backdrop", it) },
        logo = logoBlurHash?.let { FindroidImage("images/$itemId/logo", it) },
    )

fun FindroidSeasonDto.toLocalFindroidImages(itemId: Uuid): FindroidImages =
    FindroidImages(
        primary = primaryBlurHash?.let { FindroidImage("images/$itemId/primary", it) },
        backdrop = backdropBlurHash?.let { FindroidImage("images/$itemId/backdrop", it) },
        logo = logoBlurHash?.let { FindroidImage("images/$itemId/logo", it) },
        showPrimary = showPrimaryBlurHash?.let { FindroidImage("images/$seriesId/primary", it) },
        showBackdrop = showBackdropBlurHash?.let { FindroidImage("images/$seriesId/backdrop", it) },
        showLogo = showLogoBlurHash?.let { FindroidImage("images/$seriesId/logo", it) },
    )

fun FindroidEpisodeDto.toLocalFindroidImages(itemId: Uuid): FindroidImages =
    FindroidImages(
        primary = primaryBlurHash?.let { FindroidImage("images/$itemId/primary", it) },
        backdrop = backdropBlurHash?.let { FindroidImage("images/$itemId/backdrop", it) },
        logo = logoBlurHash?.let { FindroidImage("images/$itemId/logo", it) },
        showPrimary = showPrimaryBlurHash?.let { FindroidImage("images/$seriesId/primary", it) },
        showBackdrop = showBackdropBlurHash?.let { FindroidImage("images/$seriesId/backdrop", it) },
        showLogo = showLogoBlurHash?.let { FindroidImage("images/$seriesId/logo", it) },
    )

fun FindroidPartDto.toLocalFindroidImages(itemId: Uuid): FindroidImages =
    FindroidImages(
        primary = FindroidImage("images/$itemId/primary", null),
        backdrop = FindroidImage("images/$itemId/backdrop", null),
    )

// Keep unused imports suppressed cleanly? Better: omit them!
