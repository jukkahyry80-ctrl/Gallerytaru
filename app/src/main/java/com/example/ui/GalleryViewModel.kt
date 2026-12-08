package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GalleryDateGrouper
import com.example.data.GalleryPreferencesRepository
import com.example.data.MediaStorePhotoRepository
import com.example.data.PhotoRepository
import com.example.data.PreviewMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class GalleryViewModel(
    application: Application,
    private val photoRepository: PhotoRepository,
    private val preferencesRepository: GalleryPreferencesRepository
) : AndroidViewModel(application) {

    constructor(application: Application) : this(
        application = application,
        photoRepository = MediaStorePhotoRepository(application),
        preferencesRepository = GalleryPreferencesRepository(application)
    )

    private val _uiState = MutableStateFlow(GalleryUiState())
    val uiState: StateFlow<GalleryUiState> = _uiState.asStateFlow()

    private var observationJob: Job? = null
    private var pendingClearSelectionAfterShare = false

    init {
        viewModelScope.launch {
            preferencesRepository.previewMode.collect { savedMode ->
                _uiState.update { it.copy(selectedMode = savedMode) }
            }
        }
        refreshPermissionAndPhotos()
    }

    fun markShareInitiatedFromSelection() {
        val state = _uiState.value
        if (state.isSelectionMode || state.selectedPhotoKeys.isNotEmpty()) {
            pendingClearSelectionAfterShare = true
        }
    }

    fun cancelPendingShareClear() {
        pendingClearSelectionAfterShare = false
    }

    fun onReturnedFromShare() {
        if (pendingClearSelectionAfterShare) {
            pendingClearSelectionAfterShare = false
            clearSelection()
        }
    }

    fun onAppResumed() {
        onReturnedFromShare()
        refreshPermissionAndPhotos()
    }

    fun refreshPermissionAndPhotos() {
        val permState = GalleryPermissions.evaluatePermissionState(getApplication())
        _uiState.update { it.copy(permissionState = permState) }

        if (permState == GalleryPermissionState.FULL_ACCESS ||
            permState == GalleryPermissionState.PARTIAL_ACCESS
        ) {
            startObservingDevicePhotos()
        } else {
            observationJob?.cancel()
            observationJob = null
            _uiState.update { it.copy(isLoading = false, devicePhotos = emptyList()) }
        }
    }

    private fun startObservingDevicePhotos() {
        if (observationJob?.isActive == true) {
            viewModelScope.launch {
                val refreshed = GalleryDateGrouper.sortPhotosByDateDescending(
                    photoRepository.loadDevicePhotos()
                )
                _uiState.update { state ->
                    if (state.devicePhotos == refreshed && !state.isLoading) {
                        return@update state
                    }
                    val clampedFilmstrip = if (refreshed.isEmpty()) 0 else state.activeFilmstripIndex.coerceIn(0, refreshed.lastIndex)
                    val clampedViewer = state.viewerPhotoIndex?.let { idx ->
                        if (refreshed.isEmpty()) null else idx.coerceIn(0, refreshed.lastIndex)
                    }
                    state.copy(
                        isLoading = false,
                        devicePhotos = refreshed,
                        activeFilmstripIndex = clampedFilmstrip,
                        viewerPhotoIndex = clampedViewer,
                        showPhotoDetailsSheet = if (clampedViewer == null) false else state.showPhotoDetailsSheet
                    )
                }
            }
            return
        }

        _uiState.update { it.copy(isLoading = true) }
        observationJob = viewModelScope.launch {
            photoRepository.observeDevicePhotos().collect { rawList ->
                val mediaList = GalleryDateGrouper.sortPhotosByDateDescending(rawList)
                _uiState.update { state ->
                    if (state.devicePhotos == mediaList && !state.isLoading) {
                        return@update state
                    }
                    val validKeys = mediaList.mapTo(HashSet(mediaList.size)) { it.uniqueKey }
                    val prunedSelection = state.selectedPhotoKeys.intersect(validKeys)
                    val clampedFilmstrip = if (mediaList.isEmpty()) 0 else state.activeFilmstripIndex.coerceIn(0, mediaList.lastIndex)
                    val clampedViewer = state.viewerPhotoIndex?.let { idx ->
                        if (mediaList.isEmpty()) null else idx.coerceIn(0, mediaList.lastIndex)
                    }
                    state.copy(
                        isLoading = false,
                        devicePhotos = mediaList,
                        selectedPhotoKeys = prunedSelection,
                        isSelectionMode = if (state.selectedPhotoKeys.isEmpty()) state.isSelectionMode else prunedSelection.isNotEmpty(),
                        activeFilmstripIndex = clampedFilmstrip,
                        viewerPhotoIndex = clampedViewer,
                        showPhotoDetailsSheet = if (clampedViewer == null) false else state.showPhotoDetailsSheet
                    )
                }
            }
        }
    }

    fun onPreviewModeSelected(mode: PreviewMode) {
        _uiState.update { it.copy(selectedMode = mode) }
        viewModelScope.launch {
            preferencesRepository.setPreviewMode(mode)
        }
    }

    fun onPhotoTapped(index: Int) {
        val state = _uiState.value
        val mediaList = state.displayedPhotos
        if (index !in mediaList.indices) return

        if (state.isSelectionMode) {
            togglePhotoSelection(mediaList[index].uniqueKey)
        } else {
            _uiState.update { it.copy(viewerPhotoIndex = index, showPhotoDetailsSheet = false) }
        }
    }

    fun onPhotoLongPressed(mediaKey: String) {
        _uiState.update { state ->
            val updated = if (mediaKey in state.selectedPhotoKeys) {
                state.selectedPhotoKeys - mediaKey
            } else {
                state.selectedPhotoKeys + mediaKey
            }
            state.copy(
                isSelectionMode = updated.isNotEmpty(),
                selectedPhotoKeys = updated
            )
        }
    }

    fun enterSelectionMode() {
        _uiState.update { it.copy(isSelectionMode = true) }
    }

    fun togglePhotoSelection(mediaKey: String) {
        _uiState.update { state ->
            val updated = if (mediaKey in state.selectedPhotoKeys) {
                state.selectedPhotoKeys - mediaKey
            } else {
                state.selectedPhotoKeys + mediaKey
            }
            state.copy(selectedPhotoKeys = updated)
        }
    }

    fun selectAllPhotos() {
        _uiState.update { state ->
            val allKeys = state.displayedPhotos.mapTo(HashSet()) { it.uniqueKey }
            state.copy(isSelectionMode = allKeys.isNotEmpty(), selectedPhotoKeys = allKeys)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(isSelectionMode = false, selectedPhotoKeys = emptySet()) }
    }

    fun setActiveFilmstripIndex(index: Int) {
        val mediaList = _uiState.value.displayedPhotos
        if (mediaList.isEmpty()) return
        _uiState.update { it.copy(activeFilmstripIndex = index.coerceIn(0, mediaList.lastIndex)) }
    }

    fun openViewer(index: Int) {
        val mediaList = _uiState.value.displayedPhotos
        if (index !in mediaList.indices) return
        _uiState.update { it.copy(viewerPhotoIndex = index, showPhotoDetailsSheet = false) }
    }

    fun closeViewer() {
        _uiState.update { it.copy(viewerPhotoIndex = null, showPhotoDetailsSheet = false) }
    }

    fun setShowPhotoDetails(show: Boolean) {
        _uiState.update { it.copy(showPhotoDetailsSheet = show) }
    }

    fun onMediaDeleted(deletedKeys: Set<String>) {
        if (deletedKeys.isNotEmpty()) {
            _uiState.update { state ->
                val remainingDevice = state.devicePhotos.filterNot { it.uniqueKey in deletedKeys }
                val remainingPicked = state.pickedPhotos.filterNot { it.uniqueKey in deletedKeys }
                val remainingDisplayed = if (remainingDevice.isNotEmpty()) remainingDevice else remainingPicked
                val clampedFilmstrip = if (remainingDisplayed.isEmpty()) {
                    0
                } else {
                    state.activeFilmstripIndex.coerceIn(0, remainingDisplayed.lastIndex)
                }
                val clampedViewer = state.viewerPhotoIndex?.let { idx ->
                    if (remainingDisplayed.isEmpty()) null else idx.coerceIn(0, remainingDisplayed.lastIndex)
                }
                state.copy(
                    devicePhotos = remainingDevice,
                    pickedPhotos = remainingPicked,
                    isSelectionMode = false,
                    selectedPhotoKeys = emptySet(),
                    activeFilmstripIndex = clampedFilmstrip,
                    viewerPhotoIndex = clampedViewer,
                    showPhotoDetailsSheet = if (clampedViewer == null) false else state.showPhotoDetailsSheet
                )
            }
        } else {
            clearSelection()
        }
        refreshPermissionAndPhotos()
    }

    fun onPickedFallbackPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val resolved = photoRepository.resolvePickedUris(uris)
            _uiState.update { state ->
                val existingUris = state.pickedPhotos.mapTo(HashSet()) { it.contentUri }
                val combined = GalleryDateGrouper.sortPhotosByDateDescending(
                    state.pickedPhotos + resolved.filter { it.contentUri !in existingUris }
                )
                state.copy(pickedPhotos = combined)
            }
        }
    }
}
