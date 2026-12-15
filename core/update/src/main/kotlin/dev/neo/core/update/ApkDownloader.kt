package dev.neo.core.update

import io.ktor.client.HttpClient
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.ServerResponseException
import io.ktor.client.plugins.timeout
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.utils.io.readAvailable
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

sealed interface DownloadResult {
    data class Success(val file: File) : DownloadResult

    data class Failure(val reason: UpdateFailure) : DownloadResult
}

/**
 * Downloads an update's APK and keeps it only when its SHA-256 matches the manifest.
 * A file that fails the check is deleted, so a damaged or cut-off download never reaches the installer.
 */
class ApkDownloader(
    private val client: HttpClient,
    private val directory: File,
    private val ioDispatcher: CoroutineDispatcher
) {
    /** [onProgress] receives 0..100, or null while the total size is unknown. */
    suspend fun download(update: AvailableUpdate, onProgress: (percent: Int?) -> Unit): DownloadResult {
        val file = File(directory, FILE_NAME)
        val result = try {
            withContext(ioDispatcher) {
                directory.mkdirs()
                file.delete()
                fetchTo(file, update.apkUrl, onProgress)
                if (sha256Hex(file) == update.sha256.lowercase()) {
                    DownloadResult.Success(file)
                } else {
                    DownloadResult.Failure(UpdateFailure.ChecksumMismatch)
                }
            }
        } catch (e: IOException) { // no network, timeouts, disk errors
            DownloadResult.Failure(UpdateFailure.Network)
        } catch (e: ServerResponseException) { // 5xx
            DownloadResult.Failure(UpdateFailure.Network)
        } catch (e: ResponseException) { // 3xx, 4xx: the manifest points at a file that is not there
            DownloadResult.Failure(UpdateFailure.BadManifest)
        }
        if (result is DownloadResult.Failure) withContext(ioDispatcher) { file.delete() }
        return result
    }

    private suspend fun fetchTo(file: File, url: String, onProgress: (Int?) -> Unit) {
        client.prepareGet(url) {
            // The client's 30 s request limit suits JSON, not a file of tens of megabytes.
            timeout { requestTimeoutMillis = DOWNLOAD_TIMEOUT_MILLIS }
        }.execute { response ->
            val total = response.contentLength()
            val channel = response.bodyAsChannel()
            val buffer = ByteArray(BUFFER_SIZE)
            var written = 0L
            var lastPercent: Int? = -1
            file.outputStream().use { output ->
                while (true) {
                    val read = channel.readAvailable(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    written += read
                    val percent = if (total != null && total > 0) (written * 100 / total).toInt() else null
                    if (percent != lastPercent) {
                        lastPercent = percent
                        onProgress(percent)
                    }
                }
            }
        }
    }

    private companion object {
        const val FILE_NAME = "neo.apk"
        const val BUFFER_SIZE = 64 * 1024
        const val DOWNLOAD_TIMEOUT_MILLIS = 10 * 60 * 1000L
    }
}
