package com.currychawal.data.model

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * What the UI needs to know about a download. [state] is the source of
 * truth; it moves across this small machine as the download progresses.
 */
sealed interface DownloadState {
    /** No download is known to the manager yet. */
    object Idle : DownloadState

    /** [spec] is downloading. [downloaded]/[total] bytes are known. */
    data class Running(val spec: ModelSpec, val downloaded: Long, val total: Long) : DownloadState

    /** The user paused after [downloaded] bytes. Resume from here. */
    data class Paused(val spec: ModelSpec, val downloaded: Long) : DownloadState

    /** [spec] finished and passed SHA-256; the final file is in place. */
    data class Completed(val spec: ModelSpec, val file: File) : DownloadState

    /**
     * The download stopped with a problem. [reason] is safe to show a user
     * (no stack traces). [canResume] is true for transient network errors
     * (and low-storage), so the UI can offer a "resume" action later.
     */
    data class Failed(val spec: ModelSpec, val reason: String, val canResume: Boolean) : DownloadState
}

/**
 * Downloads GGUF model files into app-private storage, with pause/resume,
 * SHA-256 verification and an atomic finalize.
 *
 * Integrity model: the file is written to `<name>.part`; as bytes are read
 * they are streamed into a [MessageDigest]. On completion the digest of the
 * whole file is compared against [ModelSpec.sha256]; only a match triggers
 * the atomic rename to the final name. A mismatched or truncated download is
 * deleted, never promoted. The user's final model file is never silently
 * replaced or deleted — deletion is an explicit, separate operation
 * ([deleteModel]).
 *
 * All IO happens on [Dispatchers.IO]; nothing here touches the main thread.
 */
class ModelDownloader(
    context: Context,
    private val client: OkHttpClient = OkHttpClient(),
) {

    private val modelsDir: File = File(context.filesDir, "models").apply { mkdirs() }

    private val _state = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val state: StateFlow<DownloadState> = _state.asStateFlow()

    @Volatile
    private var paused = false

    // --- file layout -------------------------------------------------------

    fun finalFile(spec: ModelSpec): File = File(modelsDir, spec.filename)
    fun partFile(spec: ModelSpec): File = File(modelsDir, spec.filename + ".part")

    /** True when an interrupted download left a resumable `.part` file. */
    fun hasPartial(spec: ModelSpec): Boolean = partFile(spec).exists()

    fun partialBytes(spec: ModelSpec): Long = partFile(spec).length()

    /** Removes a downloaded model. Never touches an in-flight `.part`. */
    fun deleteModel(spec: ModelSpec): Boolean = finalFile(spec).delete()

    // --- lifecycle ---------------------------------------------------------

    /** Ask a running download to pause after the current chunk. */
    fun pause() {
        if (_state.value is DownloadState.Running) paused = true
    }

    /** Cancel the active download and discard the partial file. */
    fun cancel(spec: ModelSpec) {
        paused = true
        partFile(spec).delete()
        _state.value = DownloadState.Idle
    }

    /**
     * Download [spec] to completion. If a resumable `.part` exists it is
     * continued from there. Observe [state] for progress. Returns the final
     * [DownloadState] ([DownloadState.Failed] when it cannot finish).
     *
     * Cancelling the surrounding coroutine stops the download mid-way and
     * leaves the `.part` for a later resume — it does not delete it.
     */
    suspend fun download(spec: ModelSpec): DownloadState {
        return withContext(Dispatchers.IO) {
            paused = false
            _state.value = DownloadState.Running(spec, 0L, spec.sizeBytes)

            try {
                val part = partFile(spec)
                var offset = part.length()
                if (offset == 0L) part.writeText("")

                val request = Request.Builder()
                    .url(ModelCatalog.BASE_URL + spec.filename)
                    .apply { if (offset > 0L) header("Range", "bytes=$offset-") }
                    .build()

                // The digest spans the whole file: seed with any pre-existing
                // partial bytes, then fold in each new chunk as it lands.
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = offset
                if (offset > 0L) {
                    part.inputStream().use { ins ->
                        val existing = ins.readBytes()
                        digest.update(existing, 0, existing.size)
                    }
                }

                client.newCall(request).execute().use { resp ->
                    when (resp.code) {
                        206 -> { /* resume accepted */ }
                        200 -> {
                            // Server ignored our Range: restart from zero.
                            offset = 0L
                            downloaded = 0L
                            part.writeText("")
                            digest.reset()
                        }
                        else -> {
                            val s = DownloadState.Failed(
                                spec, "download could not start (HTTP ${resp.code})", canResume = true,
                            )
                            _state.value = s
                            return@withContext s
                        }
                    }

                    val body = resp.body
                    if (body == null) {
                        val s = DownloadState.Failed(spec, "empty response from server", canResume = true)
                        _state.value = s
                        return@withContext s
                    }

                    // Explicit append stream so resume continues where it left off.
                    FileOutputStream(part, true).use { out ->
                        body.byteStream().use { stream ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                ensureActive()
                                if (paused) break
                                val n = stream.read(buffer)
                                if (n < 0) break
                                out.write(buffer, 0, n)
                                digest.update(buffer, 0, n)
                                downloaded += n.toLong()
                                _state.value = DownloadState.Running(spec, downloaded, spec.sizeBytes)
                            }
                        }
                        out.flush()
                    }

                    if (paused) {
                        val s = DownloadState.Paused(spec, downloaded)
                        _state.value = s
                        return@withContext s
                    }
                    if (downloaded != spec.sizeBytes) {
                        val s = DownloadState.Failed(
                            spec, "incomplete download (got $downloaded of ${spec.sizeBytes} bytes)",
                            canResume = true,
                        )
                        _state.value = s
                        return@withContext s
                    }
                }

                // Verify the digest of the whole file, then atomically finalize.
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                if (actual != spec.sha256.lowercase()) {
                    part.delete()
                    val s = DownloadState.Failed(spec, "download failed integrity check (corrupt file)", canResume = true)
                    _state.value = s
                    return@withContext s
                }

                val finalFile = finalFile(spec)
                if (part.renameTo(finalFile)) {
                    val s = DownloadState.Completed(spec, finalFile)
                    _state.value = s
                    return@withContext s
                }
                // Rename failed (shouldn't on same volume): fall back to copy.
                part.copyTo(finalFile, overwrite = false)
                part.delete()
                if (!finalFile.exists()) {
                    val s = DownloadState.Failed(spec, "could not move the file into place", canResume = false)
                    _state.value = s
                    return@withContext s
                }
                val s = DownloadState.Completed(spec, finalFile)
                _state.value = s
                s
            } catch (e: CancellationException) {
                // Left the .part for resume; surface as resumable, then rethrow.
                val s = DownloadState.Failed(spec, "download stopped", canResume = true)
                _state.value = s
                throw e
            } catch (e: IOException) {
                val lowSpace = e.message?.contains("no space", ignoreCase = true) == true ||
                    e.cause?.message?.contains("no space", ignoreCase = true) == true
                val reason = if (lowSpace) "not enough storage to finish the download"
                else "network error while downloading"
                val s = DownloadState.Failed(spec, reason, canResume = !lowSpace)
                _state.value = s
                s
            }
        }
    }
}
