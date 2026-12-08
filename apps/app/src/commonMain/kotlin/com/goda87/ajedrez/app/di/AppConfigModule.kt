package com.goda87.ajedrez.app.di

import com.goda87.ajedrez.app.config.AppBuildConfig
import com.goda87.ajedrez.di.AppInfo
import com.goda87.ajedrez.network.NetworkConfig
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides

/** Turns the generated [AppBuildConfig] into the typed values libraries and features inject. */
@ContributesTo(AppScope::class)
@BindingContainer
public object AppConfigModule {
    @Provides
    internal fun provideAppInfo(): AppInfo = AppInfo(
        name = AppBuildConfig.APP_NAME,
        versionName = AppBuildConfig.VERSION_NAME,
        versionCode = AppBuildConfig.VERSION_CODE,
    )

    @Provides
    internal fun provideNetworkConfig(): NetworkConfig = NetworkConfig(baseUrl = AppBuildConfig.API_BASE_URL)
}
