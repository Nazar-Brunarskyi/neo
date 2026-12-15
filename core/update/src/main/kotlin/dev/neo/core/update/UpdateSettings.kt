package dev.neo.core.update

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** What the update module remembers between starts. */
interface UpdateSettings {
    val lastCheckedAt: Flow<Instant?>

    suspend fun setLastCheckedAt(instant: Instant)

    suspend fun lastSeenVersion(): String?

    suspend fun setLastSeenVersion(version: String)

    /** The newest version a notification was already shown for. */
    suspend fun lastAnnouncedVersionCode(): Int?

    suspend fun setLastAnnouncedVersionCode(versionCode: Int)
}

private val Context.updateDataStore: DataStore<Preferences> by preferencesDataStore(name = "update_settings")

/** The settings stored in this app's files. One instance per process: two stores on one file throw. */
internal fun updateSettings(context: Context): UpdateSettings =
    DataStoreUpdateSettings(context.applicationContext.updateDataStore)

internal class DataStoreUpdateSettings(private val store: DataStore<Preferences>) : UpdateSettings {

    // A damaged or unreadable file reads as "nothing remembered". Losing these values costs one extra
    // notification at most; throwing here would crash the app on every start and block its own update.
    private val data: Flow<Preferences> = store.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }

    override val lastCheckedAt: Flow<Instant?> =
        data.map { it[LAST_CHECKED_AT]?.let(Instant::ofEpochMilli) }.distinctUntilChanged()

    override suspend fun setLastCheckedAt(instant: Instant) = write { it[LAST_CHECKED_AT] = instant.toEpochMilli() }

    override suspend fun lastSeenVersion(): String? = data.first()[LAST_SEEN_VERSION]

    override suspend fun setLastSeenVersion(version: String) = write { it[LAST_SEEN_VERSION] = version }

    override suspend fun lastAnnouncedVersionCode(): Int? = data.first()[LAST_ANNOUNCED_VERSION_CODE]

    override suspend fun setLastAnnouncedVersionCode(versionCode: Int) =
        write { it[LAST_ANNOUNCED_VERSION_CODE] = versionCode }

    private suspend fun write(change: (MutablePreferences) -> Unit) {
        try {
            store.edit(change)
        } catch (e: IOException) {
            // Same reasoning as for reads: a value that was not saved is asked for again next time.
        }
    }

    private companion object {
        val LAST_CHECKED_AT = longPreferencesKey("last_checked_at")
        val LAST_SEEN_VERSION = stringPreferencesKey("last_seen_version")
        val LAST_ANNOUNCED_VERSION_CODE = intPreferencesKey("last_announced_version_code")
    }
}
