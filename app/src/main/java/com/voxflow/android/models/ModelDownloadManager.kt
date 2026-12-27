package com.voxflow.android.models

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

data class DownloadState(
    val isDownloading: Boolean = false,
    val progress: Float = 0f,
    val statusLabel: String = "",
    val error: String? = null
)

class ModelDownloadManager(private val context: Context) {

    companion object {
        private const val TAG = "ModelDownloadManager"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val asrRootDir = File(context.filesDir, "models/asr").apply { mkdirs() }
    private val llmDir = File(context.filesDir, "models/llm").apply { mkdirs() }
    private val activeJobs = mutableMapOf<String, Job>()

    private val _downloads = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val downloads: StateFlow<Map<String, DownloadState>> = _downloads.asStateFlow()

    private val _installedIds = MutableStateFlow<Set<String>>(emptySet())
    val installedIds: StateFlow<Set<String>> = _installedIds.asStateFlow()

    init {
        refreshInstalled()
    }

    fun getAsrDirectory(info: AsrModelInfo): File = File(asrRootDir, info.id)

    fun isAsrInstalled(info: AsrModelInfo): Boolean {
        val dir = getAsrDirectory(info)
        if (!dir.exists()) return false
        val files = dir.walkTopDown().filter { it.isFile }.toList()
        val hasEncoder = files.any { it.name.startsWith("encoder", true) && it.name.endsWith(".onnx", true) }
        val hasDecoder = files.any { it.name.startsWith("decoder", true) && it.name.endsWith(".onnx", true) }
        val hasJoiner = files.any { it.name.startsWith("joiner", true) && it.name.endsWith(".onnx", true) }
        val hasTokens = files.any { it.name == "tokens.txt" }
        return hasEncoder && hasDecoder && hasJoiner && hasTokens
    }

    fun getLlmFile(info: LlmModelInfo): File = File(llmDir, info.fileName)

    fun isLlmInstalled(info: LlmModelInfo): Boolean {
        val f = getLlmFile(info)
        return f.exists() && f.length() > 10_000_000L
    }

    fun refreshInstalled() {
        val set = mutableSetOf<String>()
        for (asr in ModelCatalog.asrModels) {
            if (isAsrInstalled(asr)) set.add(asr.id)
        }
        for (llm in ModelCatalog.llmModels) {
            if (isLlmInstalled(llm)) set.add(llm.id)
        }
        _installedIds.value = set
    }

    fun downloadAsrModel(info: AsrModelInfo, onComplete: (() -> Unit)? = null) {
        if (activeJobs[info.id]?.isActive == true) return
        setDownloadState(info.id, DownloadState(isDownloading = true, progress = 0f, statusLabel = "Connecting..."))

        val job = scope.launch {
            val archiveFile = File(asrRootDir, "${info.id}.tar.bz2.part")
            val targetDir = getAsrDirectory(info)
            try {
                asrRootDir.mkdirs()
                if (info.directFiles.isNotEmpty()) {
                    if (targetDir.exists()) targetDir.deleteRecursively()
                    targetDir.mkdirs()

                    val totalApprox = info.directFiles.sumOf { it.approxSizeBytes }.coerceAtLeast(1L)
                    var completedBytes = 0L

                    info.directFiles.forEachIndexed { index, fileSpec ->
                        val partFile = File(targetDir, "${fileSpec.fileName}.part")
                        val destFile = File(targetDir, fileSpec.fileName)
                        downloadFileWithProgress(
                            url = fileSpec.url,
                            destFile = partFile,
                            fallbackSize = fileSpec.approxSizeBytes
                        ) { fraction, mbDone, mbTotal ->
                            val currentFileBytes = (fraction * fileSpec.approxSizeBytes).toLong()
                            val overall = ((completedBytes + currentFileBytes).toFloat() / totalApprox.toFloat())
                                .coerceIn(0f, 0.99f)
                            setDownloadState(
                                info.id,
                                DownloadState(
                                    isDownloading = true,
                                    progress = overall,
                                    statusLabel = "File ${index + 1}/${info.directFiles.size} ($mbDone/$mbTotal MB)"
                                )
                            )
                        }
                        if (!partFile.renameTo(destFile)) {
                            throw IOException("Failed to finalize ${fileSpec.fileName}")
                        }
                        completedBytes += destFile.length()
                    }
                } else {
                    val url = info.archiveUrl
                        ?: throw IOException("No download URL configured for ${info.id}")
                    downloadFileWithProgress(
                        url = url,
                        destFile = archiveFile,
                        fallbackSize = info.approxSizeBytes
                    ) { fraction, mbDone, mbTotal ->
                        setDownloadState(
                            info.id,
                            DownloadState(
                                isDownloading = true,
                                progress = (fraction * 0.85f).coerceIn(0f, 0.85f),
                                statusLabel = "Downloading $mbDone / $mbTotal MB"
                            )
                        )
                    }

                    setDownloadState(
                        info.id,
                        DownloadState(isDownloading = true, progress = 0.88f, statusLabel = "Extracting archive...")
                    )

                    if (targetDir.exists()) targetDir.deleteRecursively()
                    targetDir.mkdirs()
                    extractTarBz2(archiveFile, targetDir)
                    archiveFile.delete()
                }

                if (!isAsrInstalled(info)) {
                    throw IOException("Downloaded model is missing encoder/decoder/joiner/tokens files.")
                }

                refreshInstalled()
                setDownloadState(info.id, DownloadState(isDownloading = false, progress = 1f, statusLabel = "Ready"))
                onComplete?.invoke()
            } catch (_: CancellationException) {
                archiveFile.delete()
                setDownloadState(info.id, DownloadState(isDownloading = false, statusLabel = "Cancelled"))
            } catch (e: Throwable) {
                archiveFile.delete()
                Log.e(TAG, "ASR download failed for ${info.id}", e)
                setDownloadState(
                    info.id,
                    DownloadState(isDownloading = false, error = e.message ?: "Download failed")
                )
            } finally {
                activeJobs.remove(info.id)
            }
        }
        activeJobs[info.id] = job
    }

    fun downloadLlmModel(info: LlmModelInfo, onComplete: (() -> Unit)? = null) {
        if (activeJobs[info.id]?.isActive == true) return
        setDownloadState(info.id, DownloadState(isDownloading = true, progress = 0f, statusLabel = "Connecting..."))

        val job = scope.launch {
            val destFile = getLlmFile(info)
            val partFile = File(llmDir, "${info.fileName}.part")
            try {
                llmDir.mkdirs()
                downloadFileWithProgress(
                    url = info.downloadUrl,
                    destFile = partFile,
                    fallbackSize = info.approxSizeBytes
                ) { fraction, mbDone, mbTotal ->
                    setDownloadState(
                        info.id,
                        DownloadState(
                            isDownloading = true,
                            progress = fraction,
                            statusLabel = "$mbDone / $mbTotal MB"
                        )
                    )
                }

                if (destFile.exists()) destFile.delete()
                if (!partFile.renameTo(destFile)) {
                    throw IOException("Failed to finalize model file.")
                }

                refreshInstalled()
                setDownloadState(info.id, DownloadState(isDownloading = false, progress = 1f, statusLabel = "Ready"))
                onComplete?.invoke()
            } catch (_: CancellationException) {
                partFile.delete()
                setDownloadState(info.id, DownloadState(isDownloading = false, statusLabel = "Cancelled"))
            } catch (e: Throwable) {
                partFile.delete()
                Log.e(TAG, "LLM download failed for ${info.id}", e)
                setDownloadState(
                    info.id,
                    DownloadState(isDownloading = false, error = e.message ?: "Download failed")
                )
            } finally {
                activeJobs.remove(info.id)
            }
        }
        activeJobs[info.id] = job
    }

    private fun downloadFileWithProgress(
        url: String,
        destFile: File,
        fallbackSize: Long,
        onProgress: (fraction: Float, mbDone: Long, mbTotal: Long) -> Unit
    ) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "VoxFlow-Android/1.0")
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}: ${response.message}")
            }
            val body = response.body ?: throw IOException("Empty response body")
            val contentLength = body.contentLength().takeIf { it > 0 } ?: fallbackSize

            body.byteStream().use { input ->
                FileOutputStream(destFile).use { output ->
                    val buf = ByteArray(64 * 1024)
                    var downloaded = 0L
                    var lastUiUpdateMs = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        output.write(buf, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastUiUpdateMs >= 150L) {
                            lastUiUpdateMs = now
                            val fraction = (downloaded.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f)
                            onProgress(fraction, downloaded / (1024 * 1024), contentLength / (1024 * 1024))
                        }
                    }
                    output.flush()
                }
            }
        }
    }

    private fun extractTarBz2(archiveFile: File, destDir: File) {
        val canonicalDest = destDir.canonicalFile
        FileInputStream(archiveFile).use { fis ->
            BufferedInputStream(fis, 64 * 1024).use { bis ->
                BZip2CompressorInputStream(bis).use { bzis ->
                    TarArchiveInputStream(bzis).use { tis ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val entry = tis.nextEntry ?: break
                            val outFile = File(canonicalDest, entry.name).canonicalFile
                            if (!outFile.path.startsWith(canonicalDest.path)) {
                                throw IOException("Blocked unsafe tar path: ${entry.name}")
                            }
                            if (entry.isDirectory) {
                                outFile.mkdirs()
                            } else {
                                outFile.parentFile?.mkdirs()
                                FileOutputStream(outFile).use { fos ->
                                    while (true) {
                                        val n = tis.read(buf)
                                        if (n == -1) break
                                        fos.write(buf, 0, n)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    suspend fun importLocalLlm(uri: Uri): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val destFile = File(llmDir, "imported_custom.litertlm")
            val partFile = File(llmDir, "imported_custom.litertlm.part")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(partFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: throw IOException("Could not open selected file.")

            if (destFile.exists()) destFile.delete()
            if (!partFile.renameTo(destFile)) {
                throw IOException("Could not save imported model.")
            }
            destFile
        }
    }

    fun cancelDownload(id: String) {
        activeJobs[id]?.cancel()
        activeJobs.remove(id)
    }

    fun deleteAsrModel(info: AsrModelInfo) {
        runCatching {
            val dir = getAsrDirectory(info)
            if (dir.exists()) dir.deleteRecursively()
        }
        refreshInstalled()
        _downloads.update { it - info.id }
    }

    fun deleteLlmModel(info: LlmModelInfo) {
        runCatching {
            val file = getLlmFile(info)
            if (file.exists()) file.delete()
            File(llmDir, "${info.fileName}.part").delete()
        }
        refreshInstalled()
        _downloads.update { it - info.id }
    }

    private fun setDownloadState(id: String, state: DownloadState) {
        _downloads.update { current -> current + (id to state) }
    }
}
