package io.github.x4cesu.palengke

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import io.github.x4cesu.palengke.ai.AiClient
import io.github.x4cesu.palengke.ai.AiKeys
import io.github.x4cesu.palengke.data.FoodReminders
import io.github.x4cesu.palengke.data.Market
import io.github.x4cesu.palengke.data.MarketDatabase
import io.github.x4cesu.palengke.kit.AppLock
import io.github.x4cesu.palengke.kit.Backups
import io.github.x4cesu.palengke.kit.DeviceTime
import io.github.x4cesu.palengke.kit.KeystoreSecretBox
import io.github.x4cesu.palengke.kit.PlainVault
import io.github.x4cesu.palengke.kit.Reminders
import io.github.x4cesu.palengke.kit.SecretBox
import io.github.x4cesu.palengke.kit.SettingsRepository
import io.github.x4cesu.palengke.update.AndroidApkInstaller
import io.github.x4cesu.palengke.update.UpdateClient
import io.github.x4cesu.palengke.update.Updater
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

open class PalengkeApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this, secrets(), aiClient()) }

    protected open fun aiClient() = AiClient()
    protected open fun secrets(): SecretBox = KeystoreSecretBox()

    override fun onCreate() {
        super.onCreate()
        container.scope.launch(Dispatchers.IO) { container.backups.deleteTemporaryFiles() }
    }
}

/** Creates each shared object once. */
class AppContainer(context: Context, secrets: SecretBox, aiClient: AiClient) {
    /** For work that must finish even when the screen closes. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val dataStore = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
    ) { context.preferencesDataStoreFile("settings") }

    val time = DeviceTime
    val settings = SettingsRepository(dataStore)

    /** This app has no files of its own, only the database. */
    val market = Market(MarketDatabase.create(context), PlainVault(File(context.filesDir, "files")), time)
    val backups = Backups(context, market, settings, time, secrets)
    val lock = AppLock()
    val ai = AiKeys(
        PreferenceDataStoreFactory.create(corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }) { context.preferencesDataStoreFile("ai_keys") },
        secrets, aiClient,
    )
    val reminders = Reminders(context, FoodReminders(market, settings, time), settings, time)
    val updater = Updater(
        UpdateClient(BuildConfig.UPDATE_URL, BuildConfig.DEBUG),
        AndroidApkInstaller(context),
        File(context.cacheDir, "updates"),
        BuildConfig.VERSION_NAME,
        dataStore,
        time,
        scope,
    )

    /** Null while loading. Shared, so that opening a page does not flicker. */
    val data by lazy { market.all.stateIn(scope, SharingStarted.WhileSubscribed(5_000), null) }

    /** Runs when the app opens, after changes, and with every alarm. */
    suspend fun refresh() {
        try {
            if (settings.current().started) reminders.refresh()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Palengke", "Could not update reminders", e)
        }
    }

    suspend fun deleteEverything() {
        market.deleteAll()
        backups.deletePrivateCopies()
        settings.clear()
        ai.clear()
        reminders.clear()
    }
}

val Context.container: AppContainer get() = (applicationContext as PalengkeApplication).container
