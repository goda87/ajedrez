package com.goda87.ajedrez.android

import android.app.Application
import com.goda87.ajedrez.android.di.AndroidAppGraph
import com.goda87.ajedrez.storage.KeystoreSecureStore
import com.goda87.ajedrez.storage.SharedPreferencesStore
import dev.zacsweers.metro.createGraphFactory
import io.ktor.client.engine.okhttp.OkHttp

class MainApplication : Application() {
    /** One graph per process. Activities read it; nothing else creates one. */
    val graph: AndroidAppGraph by lazy {
        createGraphFactory<AndroidAppGraph.Factory>().create(
            engineFactory = OkHttp,
            isDebug = BuildConfig.DEBUG,
            store = SharedPreferencesStore(this),
            secureStore = KeystoreSecureStore(this),
        )
    }
}
