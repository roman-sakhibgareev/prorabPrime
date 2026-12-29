package ru.prorabprime.data.di

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.js.Js
import org.koin.core.module.Module
import org.koin.dsl.module
import ru.prorabprime.data.image.WebImageCompressor
import ru.prorabprime.data.network.ClientIdentity
import ru.prorabprime.data.settings.BrowserStorage
import ru.prorabprime.data.settings.LocalStorageSettingsRepository
import ru.prorabprime.domain.AnalyticsTracker
import ru.prorabprime.domain.ImageCompressor
import ru.prorabprime.domain.ImageSharer
import ru.prorabprime.domain.model.ServerSettings
import ru.prorabprime.domain.repository.SettingsRepository

/** The browser's half of [dataModule]; [defaults] is where the page came from. */
fun webDataModule(defaults: ServerSettings): Module = module {
    // The browser has no place to keep a copy that survives a closed tab, so here it lives while the tab does.
    includes(memoryStorageModule)
    single<HttpClientEngine> { Js.create() }
    single {
        ClientIdentity(
            platform = "web",
            read = { BrowserStorage.get("client_instance") },
            save = { BrowserStorage.set("client_instance", it) },
        )
    }
    single<SettingsRepository> { LocalStorageSettingsRepository(defaults) }
    // The browser reports nothing.
    single<AnalyticsTracker> { AnalyticsTracker.None }
    single<ImageCompressor> { WebImageCompressor() }
    // The browser can share files only on some devices; until that is wired in, the web offers no sharing.
    single<ImageSharer> { ImageSharer.Unsupported }
}
