package dev.neo.features.power.data

import io.ktor.client.HttpClient
import io.ktor.client.request.accept
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import javax.inject.Inject
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class NetworkMenuItem(val rawHtml: String = "")

/** Two plain requests with no parameters: nothing about the owner leaves the phone. */
internal class PowerApi @Inject constructor(private val client: HttpClient, private val json: Json) {

    /** Returns the rawHtml field; throws what Ktor and kotlinx.serialization throw. */
    suspend fun fetchToday(): String = fetch(TODAY_URL)

    suspend fun fetchTomorrow(): String = fetch(TOMORROW_URL)

    private suspend fun fetch(url: String): String {
        // Read as text and decode here, so the answer's content type does not matter.
        val text = client.get(url) { accept(ContentType.Application.Json) }.bodyAsText()
        return json.decodeFromString<NetworkMenuItem>(text).rawHtml
    }

    companion object {
        const val TODAY_URL = "https://api.loe.lviv.ua/api/menu_items/238"
        const val TOMORROW_URL = "https://api.loe.lviv.ua/api/menu_items/256"
    }
}
