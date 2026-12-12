package dev.dariussbezy.rusty.manager.domain.manager

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.util.concurrent.atomic.AtomicLong

class DownloadManager(
    private val httpClient: HttpClient
) {

    private companion object {
        /** How many connections a parallel download opens. */
        const val CONNECTIONS = 4

        /** Only files at least this large are worth splitting across connections. */
        const val PARALLEL_MIN_BYTES = 8L * 1024 * 1024

        const val BUFFER = 1024 * 256
    }

    suspend fun downloadUpdate(
        url: String,
        out: File,
        onProgressUpdate: (Float?) -> Unit
    ): DownloadResult {
        return download(url, out) { progress ->
            onProgressUpdate(progress)
        }
    }

    /**
     * Starts a cancellable download using Ktor.
     * If the current [CoroutineScope] is cancelled, then the download will be cancelled.
     *
     * Large files whose server supports HTTP range requests are fetched over several
     * connections at once, which is much faster on servers that throttle a single
     * connection; anything else falls back to a single stream.
     *
     * @param url Remote src url.
     * @param out Target path to download to.
     * @param onProgressUpdate Callback for progress updates in a `[0,1]` range. `null` is emitted
     *                         once at the start to indicate a pending state.
     */
    suspend fun download(
        url: String,
        out: File,
        onProgressUpdate: (Float?) -> Unit
    ): DownloadResult {
        onProgressUpdate(null)
        out.parentFile?.mkdirs()

        val tempOut = out.resolveSibling("${out.name}.tmp")
        if (tempOut.exists()) tempOut.delete()

        try {
            // Try a parallel, multi-connection download first. Any failure (the server
            // does not support ranges, a chunk drops out, etc.) falls back to the proven
            // single-stream path below, so this can only ever be faster, never worse.
            val total = rangeSupportedLength(url)
            if (total != null && total >= PARALLEL_MIN_BYTES) {
                val ok = runCatching {
                    downloadParallel(url, tempOut, total) { copied ->
                        onProgressUpdate((copied.toFloat() / total).coerceIn(0f, 1f))
                    }
                }.getOrElse { error ->
                    if (error is CancellationException) {
                        tempOut.delete()
                        return DownloadResult.Cancelled
                    }
                    false
                }
                if (ok && tempOut.exists() && tempOut.length() == total) {
                    return finish(tempOut, out)
                }
                // Fell short: start the fallback from a clean slate.
                if (tempOut.exists()) tempOut.delete()
                onProgressUpdate(null)
            }

            return downloadStream(url, tempOut, out, onProgressUpdate)
        } catch (_: CancellationException) {
            tempOut.delete()
            return DownloadResult.Cancelled
        } catch (_: SocketTimeoutException) {
            tempOut.delete()
            return DownloadResult.Error("Download timed out")
        } catch (e: IOException) {
            tempOut.delete()
            return DownloadResult.Error("Download failed: ${e.message}")
        } catch (e: Exception) {
            tempOut.delete()
            return DownloadResult.Error(e.message ?: "Unknown download error")
        }
    }

    /** The content length when the server accepts range requests, otherwise null. */
    private suspend fun rangeSupportedLength(url: String): Long? {
        return try {
            httpClient.prepareGet(url) {
                header(HttpHeaders.Range, "bytes=0-0")
            }.execute { response ->
                if (response.status != HttpStatusCode.PartialContent) return@execute null
                // Content-Range: bytes 0-0/<total>
                val total = response.headers[HttpHeaders.ContentRange]
                    ?.substringAfter('/', "")
                    ?.toLongOrNull()
                total?.takeIf { it > 0 }
            }
        } catch (_: CancellationException) {
            throw CancellationException("cancelled")
        } catch (_: Exception) {
            null
        }
    }

    /** Downloads [url] into [tempOut] over [CONNECTIONS] ranged connections at once. */
    private suspend fun downloadParallel(
        url: String,
        tempOut: File,
        total: Long,
        onProgressUpdate: (Long) -> Unit
    ): Boolean = coroutineScope {
        RandomAccessFile(tempOut, "rw").use { it.setLength(total) }

        val span = total / CONNECTIONS
        val copied = AtomicLong(0)

        (0 until CONNECTIONS).map { index ->
            val start = index * span
            val end = if (index == CONNECTIONS - 1) total - 1 else start + span - 1
            async(Dispatchers.IO) {
                httpClient.prepareGet(url) {
                    header(HttpHeaders.Range, "bytes=$start-$end")
                }.execute { response ->
                    if (response.status != HttpStatusCode.PartialContent) {
                        throw IOException("range request refused: ${response.status}")
                    }
                    val body = response.bodyAsChannel()
                    FileChannel.open(tempOut.toPath(), StandardOpenOption.WRITE).use { channel ->
                        val buffer = ByteArray(BUFFER)
                        var position = start
                        while (true) {
                            val read = body.readAvailable(buffer)
                            if (read < 0) break
                            channel.write(ByteBuffer.wrap(buffer, 0, read), position)
                            position += read
                            onProgressUpdate(copied.addAndGet(read.toLong()))
                        }
                    }
                }
            }
        }.awaitAll()

        tempOut.length() == total
    }

    /** The original single-connection download, used as the fallback. */
    private suspend fun downloadStream(
        url: String,
        tempOut: File,
        out: File,
        onProgressUpdate: (Float?) -> Unit
    ): DownloadResult {
        var bytesCopied = 0L
        var totalBytes = 0L

        httpClient.prepareGet(url).execute { response ->
            if (!response.status.isSuccess()) {
                throw IOException("HTTP Error: ${response.status}")
            }

            val body = response.bodyAsChannel()
            totalBytes = response.contentLength() ?: 0L

            tempOut.outputStream().use { output ->
                val buffer = ByteArray(BUFFER)
                var bytesRead: Int

                while (!body.isClosedForRead) {
                    bytesRead = body.readAvailable(buffer)
                    if (bytesRead < 0) break
                    output.write(buffer, 0, bytesRead)
                    bytesCopied += bytesRead

                    if (totalBytes > 0) {
                        val progress =
                            (bytesCopied.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                        onProgressUpdate(progress)
                    } else {
                        onProgressUpdate(null)
                    }
                }
            }
        }

        if (totalBytes > 0 && bytesCopied < totalBytes) {
            val difference = totalBytes - bytesCopied
            val percentageDifference = difference.toFloat() / totalBytes.toFloat()

            // We consider a download incomplete if more than 1% of the data is missing, because
            // sometimes the content length provided by the server can be slightly off
            if (percentageDifference > 0.01f) {
                tempOut.delete()
                return DownloadResult.Error("Download incomplete. Expected $totalBytes bytes, but got $bytesCopied")
            }
        }

        return finish(tempOut, out)
    }

    private fun finish(tempOut: File, out: File): DownloadResult {
        return if (tempOut.exists() && tempOut.length() > 0) {
            if (out.exists()) out.delete()
            tempOut.renameTo(out)
            DownloadResult.Success
        } else {
            tempOut.delete()
            DownloadResult.Error("Downloaded file is empty or missing")
        }
    }
}

sealed interface DownloadResult {
    data object Success : DownloadResult
    data object Cancelled : DownloadResult
    data class Error(val debugReason: String) : DownloadResult
}
