package com.example

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.DevicePhoto
import com.example.data.GalleryPreferencesRepository
import com.example.data.MediaType
import com.example.data.PhotoRepository
import com.example.ui.GalleryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GalleryViewModelShareTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createSamplePhotos(): List<DevicePhoto> {
        return (1..4).map { idx ->
            DevicePhoto(
                id = idx.toLong(),
                contentUri = Uri.parse("content://media/external/images/media/$idx"),
                displayName = "IMG_$idx.jpg",
                dateModifiedSeconds = 1_700_000_000L + idx,
                width = 1080,
                height = 1440,
                sizeBytes = 1024L * idx,
                mimeType = "image/jpeg",
                bucketName = "Camera",
                mediaType = MediaType.PHOTO
            )
        }
    }

    private fun createViewModel(photos: List<DevicePhoto>): GalleryViewModel {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = object : PhotoRepository {
            override suspend fun loadDevicePhotos(): List<DevicePhoto> = photos
            override fun observeDevicePhotos(): Flow<List<DevicePhoto>> = flowOf(photos)
            override suspend fun resolvePickedUris(uris: List<Uri>): List<DevicePhoto> = photos
        }
        return GalleryViewModel(
            application = app,
            photoRepository = repo,
            preferencesRepository = GalleryPreferencesRepository(app)
        )
    }

    @Test
    fun `returning to app after sharing selected photos clears selection`() = runTest {
        val photos = createSamplePhotos()
        val viewModel = createViewModel(photos)
        viewModel.onPickedFallbackPhotos(photos.map { it.contentUri })
        advanceUntilIdle()

        viewModel.onPhotoLongPressed(photos[0].uniqueKey)
        viewModel.togglePhotoSelection(photos[1].uniqueKey)
        viewModel.togglePhotoSelection(photos[2].uniqueKey)

        assertTrue(viewModel.uiState.value.isSelectionMode)
        assertEquals(3, viewModel.uiState.value.selectedPhotoKeys.size)

        viewModel.markShareInitiatedFromSelection()
        viewModel.onAppResumed()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isSelectionMode)
        assertTrue(viewModel.uiState.value.selectedPhotoKeys.isEmpty())
    }

    @Test
    fun `onReturnedFromShare clears selection and onAppResumed without share keeps selection`() = runTest {
        val photos = createSamplePhotos()
        val viewModel = createViewModel(photos)
        viewModel.onPickedFallbackPhotos(photos.map { it.contentUri })
        advanceUntilIdle()

        viewModel.onPhotoLongPressed(photos[0].uniqueKey)
        viewModel.togglePhotoSelection(photos[1].uniqueKey)
        assertEquals(2, viewModel.uiState.value.selectedPhotoKeys.size)

        // Resuming without initiating share must keep selection intact
        viewModel.onAppResumed()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isSelectionMode)
        assertEquals(2, viewModel.uiState.value.selectedPhotoKeys.size)

        // Cancelled share launch must keep selection intact
        viewModel.markShareInitiatedFromSelection()
        viewModel.cancelPendingShareClear()
        viewModel.onAppResumed()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isSelectionMode)
        assertEquals(2, viewModel.uiState.value.selectedPhotoKeys.size)

        // Completed share return clears selection
        viewModel.markShareInitiatedFromSelection()
        viewModel.onReturnedFromShare()
        assertFalse(viewModel.uiState.value.isSelectionMode)
        assertTrue(viewModel.uiState.value.selectedPhotoKeys.isEmpty())
    }
}
