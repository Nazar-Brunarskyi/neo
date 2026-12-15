package dev.neo.core.update

import io.ktor.client.HttpClient
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.ServerResponseException
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import java.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

sealed interface FeedResult {
    data class Success(val manifest: UpdateManifest) : FeedResult

    data class Failure(val reason: UpdateFailure) : FeedResult
}

/** Reads `update.json` from the address the build was given. Never throws, except on cancellation. */
class UpdateFeed(private val client: HttpClient, private val json: Json, private val feedUrl: String) {
    suspend fun fetch(): FeedResult {
        if (feedUrl.isBlank()) return FeedResult.Failure(UpdateFailure.NotConfigured)
        return try {
            // Read as text and parse here: GitHub serves release assets as application/octet-stream,
            // which content negotiation would refuse.
            val manifest = json.decodeFromString<UpdateManifest>(client.get(feedUrl).bodyAsText())
            if (manifest.isUsable()) FeedResult.Success(manifest) else FeedResult.Failure(UpdateFailure.BadManifest)
        } catch (e: IOException) { // no network, includes Ktor timeouts
            FeedResult.Failure(UpdateFailure.Network)
        } catch (e: ServerResponseException) { // 5xx
            FeedResult.Failure(UpdateFailure.Network)
        } catch (e: ResponseException) { // 3xx, 4xx
            FeedResult.Failure(UpdateFailure.BadManifest)
        } catch (e: SerializationException) { // not JSON (a Wi-Fi login page) or a field is missing
            FeedResult.Failure(UpdateFailure.BadManifest)
        }
    }

    private fun UpdateManifest.isUsable(): Boolean = versionCode > 0 &&
        versionName.isNotBlank() &&
        resolveApkUrl(feedUrl, apk) != null &&
        SHA_256.matches(sha256)

    private companion object {
        val SHA_256 = Regex("[0-9a-fA-F]{64}")
    }
}
