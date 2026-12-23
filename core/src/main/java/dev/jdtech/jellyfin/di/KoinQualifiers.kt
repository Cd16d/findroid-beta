package dev.jdtech.jellyfin.di

import org.koin.core.qualifier.named

val ApplicationScopeQualifier = named("applicationScope")
val DownloadHttpClientQualifier = named("downloadHttpClient")
