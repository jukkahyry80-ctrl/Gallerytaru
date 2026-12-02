package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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

    init {
        viewModelScope.launch {
            preferencesRepository.previewMode.collect { savedMode ->
                _uiState.update { it.copy(selectedMode = savedMode) }
            }
        }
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
                val refreshed = photoRepository.loadDevicePhotos()
                _uiState.update { state ->
                    val clampedFilmstrip = if (refreshed.isEmpty()) 0 else state.activeFilmstripIndex.coerceIn(0, refreshed.lastIndex)
                    state.copy(
                        isLoading = false,
                        devicePhotos = refreshed,
                        activeFilmstripIndex = clampedFilmstrip
                    )
                }
            }
            return
        }

        _uiState.update { it.copy(isLoading = true) }
        observationJob = viewModelScope.launch {
            photoRepository.observeDevicePhotos().collect { photos ->
                _uiState.update { state ->
                    val validIds = photos.mapTo(HashSet(photos.size)) { it.id }
                    val prunedSelection = state.selectedPhotoIds.intersect(validIds)
                    val clampedFilmstrip = if (photos.isEmpty()) 0 else state.activeFilmstripIndex.coerceIn(0, photos.lastIndex)
                    state.copy(
                        isLoading = false,
                        devicePhotos = photos,
                        selectedPhotoIds = prunedSelection,
                        isSelectionMode = state.isSelectionMode && prunedSelection.isNotEmpty(),
                        activeFilmstripIndex = clampedFilmstrip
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
        val photos = state.displayedPhotos
        if (index !in photos.indices) return

        if (state.isSelectionMode) {
            togglePhotoSelection(photos[index].id)
        } else {
            _uiState.update { it.copy(viewerPhotoIndex = index, showPhotoDetailsSheet = false) }
        }
    }

    fun onPhotoLongPressed(photoId: Long) {
        _uiState.update { state ->
            val updated = if (photoId in state.selectedPhotoIds) {
                state.selectedPhotoIds - photoId
            } else {
                state.selectedPhotoIds + photoId
            }
            state.copy(
                isSelectionMode = updated.isNotEmpty(),
                selectedPhotoIds = updated
            )
        }
    }

    fun enterSelectionMode() {
        _uiState.update { it.copy(isSelectionMode = true) }
    }

    fun togglePhotoSelection(photoId: Long) {
        _uiState.update { state ->
            val updated = if (photoId in state.selectedPhotoIds) {
                state.selectedPhotoIds - photoId
            } else {
                state.selectedPhotoIds + photoId
            }
            state.copy(selectedPhotoIds = updated)
        }
    }

    fun selectAllPhotos() {
        _uiState.update { state ->
            val allIds = state.displayedPhotos.mapTo(HashSet()) { it.id }
            state.copy(isSelectionMode = allIds.isNotEmpty(), selectedPhotoIds = allIds)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(isSelectionMode = false, selectedPhotoIds = emptySet()) }
    }

    fun setActiveFilmstripIndex(index: Int) {
        val photos = _uiState.value.displayedPhotos
        if (photos.isEmpty()) return
        _uiState.update { it.copy(activeFilmstripIndex = index.coerceIn(0, photos.lastIndex)) }
    }

    fun openViewer(index: Int) {
        val photos = _uiState.value.displayedPhotos
        if (index !in photos.indices) return
        _uiState.update { it.copy(viewerPhotoIndex = index, showPhotoDetailsSheet = false) }
    }

    fun closeViewer() {
        _uiState.update { it.copy(viewerPhotoIndex = null, showPhotoDetailsSheet = false) }
    }

    fun setShowPhotoDetails(show: Boolean) {
        _uiState.update { it.copy(showPhotoDetailsSheet = show) }
    }

    fun onPickedFallbackPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val resolved = photoRepository.resolvePickedUris(uris)
            _uiState.update { state ->
                val existingUris = state.pickedPhotos.mapTo(HashSet()) { it.contentUri }
                val combined = state.pickedPhotos + resolved.filter { it.contentUri !in existingUris }
                state.copy(pickedPhotos = combined)
            }
        }
    }
}
