package dev.floxy

import android.app.Application
import dev.floxy.core.XrayEngine
import dev.floxy.data.PreferencesStore
import dev.floxy.data.SecretStore
import dev.floxy.data.openProfileStore
import dev.floxy.profiles.ProfileRepository
import dev.floxy.profiles.SubscriptionWorker

internal class FloxyApp : Application() {
    val preferences by lazy { PreferencesStore(this) }
    val engine by lazy { XrayEngine() }
    val profiles by lazy {
        ProfileRepository(openProfileStore(this), SecretStore(), engine)
    }

    override fun onCreate() {
        super.onCreate()
        SubscriptionWorker.schedule(this)
    }
}
