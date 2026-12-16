package dev.neo.features.power.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.neo.features.power.model.Outage
import dev.neo.features.power.model.PowerData
import dev.neo.features.power.model.Publication
import dev.neo.features.power.model.TodayOutcome
import java.io.IOException
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal interface PowerStore {
    val data: Flow<PowerData>

    /** One atomic read-modify-write. */
    suspend fun update(transform: (PowerData) -> PowerData)
}

private val Context.powerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "power_settings",
    corruptionHandler = powerSettingsCorruptionHandler()
)

/**
 * A corrupted file is started again from empty. Without this every edit fails on the unreadable file,
 * so the chosen group and every refresh would be lost until the app data is wiped.
 */
internal fun powerSettingsCorruptionHandler(): ReplaceFileCorruptionHandler<Preferences> =
    ReplaceFileCorruptionHandler { emptyPreferences() }

/** One instance per process: two stores on one file throw. */
internal fun powerStore(context: Context): PowerStore = DataStorePowerStore(context.applicationContext.powerDataStore)

@Serializable
private data class StoredOutage(val start: Int, val end: Int)

@Serializable
private data class StoredPublication(
    val date: String,
    val asOf: String?,
    val groups: Map<String, List<StoredOutage>>
)

internal class DataStorePowerStore(private val store: DataStore<Preferences>) : PowerStore {

    // A file that cannot be read (a disk error) reads as "nothing saved", while throwing here would crash
    // the app on every start. A corrupted file never gets here: the corruption handler replaces it.
    override val data: Flow<PowerData> = store.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map(::read)
        .distinctUntilChanged()

    override suspend fun update(transform: (PowerData) -> PowerData) {
        try {
            store.edit { preferences -> write(preferences, transform(read(preferences))) }
        } catch (e: IOException) {
            // A value that was not saved is fetched again by the next refresh.
        }
    }

    private fun read(preferences: Preferences): PowerData {
        val publications = preferences.asMap().entries
            .filter { it.key.name.startsWith(PUBLICATION_PREFIX) }
            .mapNotNull { (it.value as? String)?.let(::decodePublication) }
            .associateBy { it.date }
        return PowerData(
            group = preferences[GROUP],
            publications = publications,
            lastCheckedAt = preferences[LAST_CHECKED_AT]?.let(Instant::ofEpochMilli),
            // An unknown name (a newer app wrote it) reads as "no answer yet".
            lastOutcome = preferences[LAST_OUTCOME]?.let { name -> TodayOutcome.entries.firstOrNull { it.name == name } },
            lockScreenStatus = preferences[LOCK_SCREEN_STATUS] ?: false
        )
    }

    private fun write(preferences: MutablePreferences, data: PowerData) {
        setOrRemove(preferences, GROUP, data.group)
        setOrRemove(preferences, LAST_CHECKED_AT, data.lastCheckedAt?.toEpochMilli())
        setOrRemove(preferences, LAST_OUTCOME, data.lastOutcome?.name)
        // Off is stored as no key at all, so the default and "off" are the same file.
        setOrRemove(preferences, LOCK_SCREEN_STATUS, true.takeIf { data.lockScreenStatus })
        val keep = data.publications.keys.map { publicationKey(it).name }.toSet()
        preferences.asMap().keys
            .filter { it.name.startsWith(PUBLICATION_PREFIX) && it.name !in keep }
            .forEach { preferences.remove(it) }
        for ((date, publication) in data.publications) {
            preferences[publicationKey(date)] = Json.encodeToString(StoredPublication.serializer(), publication.toStored())
        }
    }

    private fun <T> setOrRemove(preferences: MutablePreferences, key: Preferences.Key<T>, value: T?) {
        if (value == null) preferences.remove(key) else preferences[key] = value
    }

    private fun decodePublication(text: String): Publication? = try {
        Json.decodeFromString(StoredPublication.serializer(), text).toModel()
    } catch (e: SerializationException) { // one damaged publication must not hide the others
        null
    } catch (e: DateTimeException) {
        null
    }

    private fun publicationKey(date: LocalDate) = stringPreferencesKey(PUBLICATION_PREFIX + date)

    private fun Publication.toStored() = StoredPublication(
        date = date.toString(),
        asOf = asOf?.toString(),
        groups = groups.mapValues { (_, outages) -> outages.map { StoredOutage(it.startMinute, it.endMinute) } }
    )

    private fun StoredPublication.toModel() = Publication(
        date = LocalDate.parse(date),
        asOf = asOf?.let(LocalDateTime::parse),
        groups = groups.mapValues { (_, outages) -> outages.map { Outage(it.start, it.end) } }
    )

    private companion object {
        const val PUBLICATION_PREFIX = "publication_"
        val GROUP = stringPreferencesKey("group")
        val LAST_CHECKED_AT = longPreferencesKey("last_checked_at")
        val LAST_OUTCOME = stringPreferencesKey("last_outcome")
        val LOCK_SCREEN_STATUS = booleanPreferencesKey("lock_screen_status")
    }
}
