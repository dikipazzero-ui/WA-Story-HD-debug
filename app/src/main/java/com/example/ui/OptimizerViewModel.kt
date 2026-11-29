package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MediaStorageHelper
import com.example.data.PhotoOptimizerEngine
import com.example.data.SaveResult
import com.example.data.VideoOptimizerEngine
import com.example.model.MediaMode
import com.example.model.MediaStats
import com.example.model.PhotoAspectTarget
import com.example.model.PhotoConfig
import com.example.model.PhotoResolutionTarget
import com.example.model.PhotoSessionState
import com.example.model.VideoFpsMode
import com.example.model.VideoPartResult
import com.example.model.VideoQualityPreset
import com.example.model.VideoSessionState
import com.example.model.VideoSplitMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

sealed interface UiEvent {
    data class Toast(val message: String, val isError: Boolean = false) : UiEvent
    data class LaunchSafSave(val file: File, val mimeType: String, val suggestedName: String) : UiEvent
}

data class ReadyUploadMedia(
    val file: File,
    val fileName: String,
    val mimeType: String
)

data class MainUiState(
    val mediaMode: MediaMode = MediaMode.NONE,
    val photo: PhotoSessionState = PhotoSessionState(),
    val video: VideoSessionState = VideoSessionState(),
    val latestReadyMedia: ReadyUploadMedia? = null
)

class OptimizerViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private var photoJob: Job? = null
    private var videoJob: Job? = null
    private var pendingSafFile: File? = null

    fun onMediaPicked(uri: Uri) {
        val context = getApplication<Application>()
        val info = MediaStorageHelper.queryFileInfo(context, uri)
        val mime = info.mimeType.lowercase()

        when {
            mime.startsWith("image/") -> loadPhoto(uri, info.displayName, info.sizeBytes, info.extension)
            mime.startsWith("video/") -> loadVideo(uri, info.displayName, info.sizeBytes)
            else -> emitToast("Format file tidak didukung. Pilih foto atau video.", isError = true)
        }
    }

    private fun loadPhoto(uri: Uri, fileName: String, sizeBytes: Long, ext: String) {
        cancelVideoProcessing(silent = true)
        photoJob?.cancel()

        _uiState.update {
            it.copy(
                mediaMode = MediaMode.PHOTO,
                photo = PhotoSessionState(
                    sourceUri = uri,
                    fileName = fileName,
                    origStats = MediaStats(sizeBytes = sizeBytes, formatLabel = ext),
                    isProcessing = true,
                    config = PhotoConfig()
                )
            )
        }

        viewModelScope.launch {
            runCatching {
                val decoded = PhotoOptimizerEngine.decodeOrientedBitmap(getApplication(), uri)
                _uiState.update { state ->
                    state.copy(
                        photo = state.photo.copy(
                            sourceBitmap = decoded.bitmap,
                            origStats = state.photo.origStats.copy(
                                width = decoded.originalWidth,
                                height = decoded.originalHeight
                            )
                        )
                    )
                }
                runPhotoOptimizeNow()
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Gagal memuat gambar. Coba file lain.", isError = true)
                resetWorkspace()
            }
        }
    }

    fun applyWaAntiBlurPreset() {
        updatePhotoConfig(debounced = false) {
            PhotoConfig(
                resolutionTarget = PhotoResolutionTarget.P1080,
                aspectTarget = it.aspectTarget,
                sharpen = 40,
                contrast = 8,
                saturation = 8,
                quality = 92,
                smartCap = true
            )
        }
        emitToast("Preset \"WA Anti-Blur HD\" diterapkan!")
    }

    fun resetPhotoFilters() {
        updatePhotoConfig(debounced = false) {
            it.copy(sharpen = 0, contrast = 0, saturation = 0)
        }
    }

    fun setPhotoResolution(target: PhotoResolutionTarget) {
        updatePhotoConfig(debounced = false) { it.copy(resolutionTarget = target) }
    }

    fun setPhotoAspect(target: PhotoAspectTarget) {
        updatePhotoConfig(debounced = false) { it.copy(aspectTarget = target) }
    }

    fun setPhotoSharpen(value: Int) {
        updatePhotoConfig(debounced = true) { it.copy(sharpen = value) }
    }

    fun setPhotoContrast(value: Int) {
        updatePhotoConfig(debounced = true) { it.copy(contrast = value) }
    }

    fun setPhotoSaturation(value: Int) {
        updatePhotoConfig(debounced = true) { it.copy(saturation = value) }
    }

    fun setPhotoQuality(value: Int) {
        updatePhotoConfig(debounced = true) { it.copy(quality = value) }
    }

    fun setPhotoSmartCap(enabled: Boolean) {
        updatePhotoConfig(debounced = false) { it.copy(smartCap = enabled) }
    }

    private fun updatePhotoConfig(debounced: Boolean, transform: (PhotoConfig) -> PhotoConfig) {
        _uiState.update { state ->
            state.copy(
                photo = state.photo.copy(config = transform(state.photo.config))
            )
        }
        photoJob?.cancel()
        photoJob = viewModelScope.launch {
            if (debounced) delay(90)
            runPhotoOptimizeNow()
        }
    }

    private suspend fun runPhotoOptimizeNow() {
        val current = _uiState.value.photo
        val sourceBitmap = current.sourceBitmap ?: return

        _uiState.update { it.copy(photo = it.photo.copy(isProcessing = true)) }

        val context = getApplication<Application>()
        val baseName = current.fileName.substringBeforeLast('.').ifBlank { "foto" }
        val cleanBase = baseName.replace(Regex("[^A-Za-z0-9_\\-]"), "_")
        val outFile = File(context.cacheDir, "optimized_photo/${cleanBase}_WA_HD.jpg")

        runCatching {
            val result = PhotoOptimizerEngine.optimizePhoto(
                context = context,
                source = sourceBitmap,
                config = current.config,
                outputFile = outFile
            )
            val matchedOrig = PhotoOptimizerEngine.buildMatchedOriginalPreview(
                source = sourceBitmap,
                targetWidth = result.outputWidth,
                targetHeight = result.outputHeight,
                aspectTarget = current.config.aspectTarget
            )
            val readyName = "${cleanBase}_WA_HD.jpg"
            _uiState.update { state ->
                state.copy(
                    photo = state.photo.copy(
                        originalPreviewBitmap = matchedOrig,
                        optimizedPreviewBitmap = result.previewBitmap,
                        outputFile = result.outputFile,
                        newStats = MediaStats(
                            width = result.outputWidth,
                            height = result.outputHeight,
                            sizeBytes = result.outputBytes,
                            formatLabel = "JPG"
                        ),
                        isSafeSize = result.isSafeSize,
                        isProcessing = false
                    ),
                    latestReadyMedia = ReadyUploadMedia(
                        file = result.outputFile,
                        fileName = readyName,
                        mimeType = "image/jpeg"
                    )
                )
            }
        }.onFailure { err ->
            if (err !is CancellationException) {
                _uiState.update { it.copy(photo = it.photo.copy(isProcessing = false)) }
                emitToast("Gagal memproses foto: ${err.localizedMessage}", isError = true)
            }
        }
    }

    fun saveOptimizedPhoto() {
        val photo = _uiState.value.photo
        val file = photo.outputFile ?: return
        val baseName = photo.fileName.substringBeforeLast('.').ifBlank { "foto" }
        val displayName = "${baseName}_WA_HD.jpg"

        viewModelScope.launch {
            when (val res = MediaStorageHelper.saveImageToGallery(getApplication(), file, displayName)) {
                is SaveResult.SavedToGallery -> {
                    emitToast("Foto HD tersimpan ke Galeri (Pictures/WA Story HD)!")
                }
                is SaveResult.NeedsSafCreateDocument -> {
                    pendingSafFile = res.file
                    _events.tryEmit(UiEvent.LaunchSafSave(res.file, res.mimeType, res.suggestedName))
                }
                is SaveResult.Error -> {
                    emitToast(res.message, isError = true)
                }
            }
        }
    }

    fun shareOptimizedPhoto() {
        val file = _uiState.value.photo.outputFile ?: return
        runCatching {
            MediaStorageHelper.shareMediaFile(getApplication(), file, "image/jpeg")
        }.onFailure {
            emitToast("Tidak dapat membuka menu bagikan.", isError = true)
        }
    }

    fun preparePhotoForWaWeb(): Boolean {
        val photo = _uiState.value.photo
        val file = photo.outputFile ?: return false
        val baseName = photo.fileName.substringBeforeLast('.').ifBlank { "foto" }
        val cleanBase = baseName.replace(Regex("[^A-Za-z0-9_\\-]"), "_")
        _uiState.update {
            it.copy(
                latestReadyMedia = ReadyUploadMedia(
                    file = file,
                    fileName = "${cleanBase}_WA_HD.jpg",
                    mimeType = "image/jpeg"
                )
            )
        }
        emitToast("Foto siap diunggah! Pilih ikon + di Status WA Web.")
        return true
    }

    // =====================================
    // VIDEO OPTIMIZER & AUTO-SPLITTER
    // =====================================

    private fun loadVideo(uri: Uri, fileName: String, sizeBytes: Long) {
        photoJob?.cancel()
        cancelVideoProcessing(silent = true)

        _uiState.update {
            it.copy(
                mediaMode = MediaMode.VIDEO,
                video = VideoSessionState(
                    sourceUri = uri,
                    fileName = fileName
                )
            )
        }

        viewModelScope.launch {
            runCatching {
                val meta = VideoOptimizerEngine.inspectVideo(getApplication(), uri, sizeBytes)
                _uiState.update { state ->
                    state.copy(video = state.video.copy(meta = meta))
                }
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Gagal membaca metadata video.", isError = true)
                resetWorkspace()
            }
        }
    }

    fun setVideoSplitMode(mode: VideoSplitMode) {
        _uiState.update { it.copy(video = it.video.copy(config = it.video.config.copy(splitMode = mode))) }
    }

    fun setVideoQualityPreset(preset: VideoQualityPreset) {
        _uiState.update { it.copy(video = it.video.copy(config = it.video.config.copy(qualityPreset = preset))) }
    }

    fun setVideoFpsMode(mode: VideoFpsMode) {
        _uiState.update { it.copy(video = it.video.copy(config = it.video.config.copy(fpsMode = mode))) }
    }

    fun setVideoHdSharpen(value: Int) {
        _uiState.update { it.copy(video = it.video.copy(config = it.video.config.copy(hdSharpen = value))) }
    }

    fun setVideoBrightness(value: Int) {
        _uiState.update { it.copy(video = it.video.copy(config = it.video.config.copy(brightness = value))) }
    }

    fun setVideoContrast(value: Int) {
        _uiState.update { it.copy(video = it.video.copy(config = it.video.config.copy(contrast = value))) }
    }

    fun startVideoProcessing() {
        val videoState = _uiState.value.video
        val sourceUri = videoState.sourceUri ?: return
        if (videoState.isProcessing) return

        val baseName = videoState.fileName.substringBeforeLast('.').ifBlank { "StoryVideo" }

        videoJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    video = it.video.copy(
                        isProcessing = true,
                        currentPart = 1,
                        currentPartProgress = 0,
                        parts = emptyList()
                    )
                )
            }

            runCatching {
                VideoOptimizerEngine.processAndSplitVideo(
                    context = getApplication(),
                    sourceUri = sourceUri,
                    baseName = baseName,
                    meta = videoState.meta,
                    config = videoState.config,
                    onSegmentProgress = { part, total, pct ->
                        _uiState.update { state ->
                            state.copy(
                                video = state.video.copy(
                                    currentPart = part,
                                    totalParts = total,
                                    currentPartProgress = pct
                                )
                            )
                        }
                    },
                    onPartCompleted = { partResult ->
                        _uiState.update { state ->
                            state.copy(
                                video = state.video.copy(
                                    parts = state.video.parts + partResult
                                ),
                                latestReadyMedia = ReadyUploadMedia(
                                    file = partResult.file,
                                    fileName = partResult.fileName,
                                    mimeType = "video/mp4"
                                )
                            )
                        }
                    }
                )
            }.onSuccess {
                val count = _uiState.value.video.parts.size
                emitToast("Selesai! $count bagian video HD siap disimpan.")
            }.onFailure { err ->
                if (err !is CancellationException) {
                    emitToast("Gagal memproses video: ${err.localizedMessage}", isError = true)
                }
            }

            _uiState.update { it.copy(video = it.video.copy(isProcessing = false)) }
        }
    }

    fun cancelVideoProcessing(silent: Boolean = false) {
        if (videoJob?.isActive == true) {
            videoJob?.cancel()
            _uiState.update { it.copy(video = it.video.copy(isProcessing = false)) }
            if (!silent) emitToast("Proses video dibatalkan.")
        }
    }

    fun saveVideoPart(part: VideoPartResult) {
        viewModelScope.launch {
            when (val res = MediaStorageHelper.saveVideoToGallery(getApplication(), part.file, part.fileName)) {
                is SaveResult.SavedToGallery -> {
                    _uiState.update { state ->
                        state.copy(
                            video = state.video.copy(
                                parts = state.video.parts.map {
                                    if (it.partNumber == part.partNumber) it.copy(savedToGallery = true) else it
                                }
                            )
                        )
                    }
                    emitToast("Part ${part.partNumber} tersimpan ke Galeri (Movies/WA Story HD)!")
                }
                is SaveResult.NeedsSafCreateDocument -> {
                    pendingSafFile = res.file
                    _events.tryEmit(UiEvent.LaunchSafSave(res.file, res.mimeType, res.suggestedName))
                }
                is SaveResult.Error -> {
                    emitToast(res.message, isError = true)
                }
            }
        }
    }

    fun saveAllVideoParts() {
        val parts = _uiState.value.video.parts
        if (parts.isEmpty()) return
        viewModelScope.launch {
            var savedCount = 0
            for (part in parts) {
                when (val res = MediaStorageHelper.saveVideoToGallery(getApplication(), part.file, part.fileName)) {
                    is SaveResult.SavedToGallery -> {
                        savedCount++
                        _uiState.update { state ->
                            state.copy(
                                video = state.video.copy(
                                    parts = state.video.parts.map {
                                        if (it.partNumber == part.partNumber) it.copy(savedToGallery = true) else it
                                    }
                                )
                            )
                        }
                    }
                    is SaveResult.NeedsSafCreateDocument -> {
                        pendingSafFile = res.file
                        _events.tryEmit(UiEvent.LaunchSafSave(res.file, res.mimeType, res.suggestedName))
                        return@launch
                    }
                    is SaveResult.Error -> {
                        emitToast(res.message, isError = true)
                        return@launch
                    }
                }
            }
            if (savedCount > 0) {
                emitToast("$savedCount bagian video HD tersimpan ke Galeri (Movies/WA Story HD)!")
            }
        }
    }

    fun shareVideoPart(part: VideoPartResult) {
        runCatching {
            MediaStorageHelper.shareMediaFile(getApplication(), part.file, "video/mp4")
        }.onFailure {
            emitToast("Tidak dapat membuka menu bagikan.", isError = true)
        }
    }

    fun prepareVideoPartForWaWeb(part: VideoPartResult) {
        _uiState.update {
            it.copy(
                latestReadyMedia = ReadyUploadMedia(
                    file = part.file,
                    fileName = part.fileName,
                    mimeType = "video/mp4"
                )
            )
        }
        emitToast("${part.fileName} siap diunggah lewat WA Web!")
    }

    fun completeSafSave(destUri: Uri?) {
        val file = pendingSafFile ?: return
        pendingSafFile = null
        if (destUri == null) return

        viewModelScope.launch {
            MediaStorageHelper.copyFileToSafUri(getApplication(), file, destUri)
                .onSuccess { emitToast("File HD berhasil disimpan!") }
                .onFailure { emitToast("Gagal menyimpan file.", isError = true) }
        }
    }

    fun resetWorkspace() {
        photoJob?.cancel()
        cancelVideoProcessing(silent = true)
        val preservedReady = _uiState.value.latestReadyMedia?.takeIf { it.file.exists() }
        _uiState.value = MainUiState(latestReadyMedia = preservedReady)
    }

    private fun emitToast(message: String, isError: Boolean = false) {
        _events.tryEmit(UiEvent.Toast(message, isError))
    }

    override fun onCleared() {
        super.onCleared()
        photoJob?.cancel()
        videoJob?.cancel()
    }
}
