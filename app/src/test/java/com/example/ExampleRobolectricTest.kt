package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import coil.decode.ImageDecoderDecoder
import com.example.data.DevicePhoto
import com.example.data.MediaType
import com.example.util.GalleryImageLoader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Galleria", appName)
  }

  @Test
  fun `device photo detects gif by mime type or extension`() {
    val gifByMime = DevicePhoto(
      id = 1L,
      contentUri = Uri.parse("content://media/external/images/media/1"),
      displayName = "funny_cat",
      dateModifiedSeconds = 100L,
      width = 400,
      height = 300,
      sizeBytes = 1024L,
      mimeType = "image/gif",
      bucketName = "Downloads",
      mediaType = MediaType.PHOTO
    )
    val gifByExt = gifByMime.copy(id = 2L, displayName = "dance.GIF", mimeType = "image/*")
    val regularJpg = gifByMime.copy(id = 3L, displayName = "photo.jpg", mimeType = "image/jpeg")
    val videoFile = gifByMime.copy(id = 4L, displayName = "clip.gif.mp4", mimeType = "video/mp4", mediaType = MediaType.VIDEO)

    assertTrue(gifByMime.isGif)
    assertTrue(gifByExt.isGif)
    assertFalse(regularJpg.isGif)
    assertFalse(videoFile.isGif)
  }

  @Test
  fun `image loader registers gif decoder`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val loader = GalleryImageLoader.get(context)
    val hasGifDecoder = loader.components.decoderFactories.any { it is ImageDecoderDecoder.Factory }
    assertTrue(hasGifDecoder)
  }
}
