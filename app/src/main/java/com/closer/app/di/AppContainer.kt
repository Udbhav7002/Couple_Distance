package com.closer.app.di

import android.content.Context
import com.closer.app.backend.AuthManager
import com.closer.app.backend.Backend
import com.closer.app.backend.FirebaseBackend
import com.closer.app.backend.relay.LiveRelayBackend
import com.closer.app.data.CoupleHub
import com.closer.app.data.SettingsStore
import com.closer.app.data.SnapshotStore
import com.closer.app.location.LocationEngine
import com.closer.app.notify.Notifier
import com.google.firebase.FirebaseApp

/**
 * Deliberately tiny manual DI — one container, one locator, no framework.
 */
class AppContainer(
    context: Context,
    val backend: Backend =
        if (FirebaseApp.getApps(context.applicationContext).isNotEmpty()) FirebaseBackend()
        else LiveRelayBackend(context.applicationContext),
) {
    val appContext: Context = context.applicationContext
    val settings = SettingsStore(appContext)
    val snapshots = SnapshotStore(appContext)
    val locationEngine = LocationEngine(appContext)
    val notifier = Notifier(appContext)
    val authManager = AuthManager(appContext)
    val coupleHub = CoupleHub()

    val usingFirebase: Boolean get() = backend is FirebaseBackend
}

object Locator {
    @Volatile
    lateinit var container: AppContainer
        internal set

    @Synchronized
    fun init(context: Context): AppContainer {
        if (!::container.isInitialized) container = AppContainer(context)
        return container
    }

    fun currentOrNull(): AppContainer? =
        if (::container.isInitialized) container else null

    fun setForTesting(c: AppContainer) {
        container = c
    }
}
