package com.example

import com.example.data.MediaType
import com.example.data.PreviewMode
import com.example.util.ShareHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

  @Test
  fun `preview modes include all four display modes`() {
    assertEquals(4, PreviewMode.entries.size)
    assertTrue(PreviewMode.GRID in PreviewMode.entries)
    assertTrue(PreviewMode.MOSAIC in PreviewMode.entries)
    assertTrue(PreviewMode.CARDS in PreviewMode.entries)
    assertTrue(PreviewMode.FILMSTRIP in PreviewMode.entries)
  }

  @Test
  fun `media types include photo and video`() {
    assertEquals(2, MediaType.entries.size)
    assertTrue(MediaType.PHOTO in MediaType.entries)
    assertTrue(MediaType.VIDEO in MediaType.entries)
  }

  @Test
  fun `share helper date and duration formatting work correctly`() {
    assertEquals("", ShareHelper.formatPhotoDate(0L))
    assertEquals("", ShareHelper.formatPhotoDateTime(-1L))
    assertTrue(ShareHelper.formatPhotoDate(1700000000L).isNotBlank())
    assertTrue(ShareHelper.formatPhotoDateTime(1700000000L).isNotBlank())

    assertEquals("", ShareHelper.formatDuration(0L))
    assertEquals("0:14", ShareHelper.formatDuration(14_000L))
    assertEquals("1:05", ShareHelper.formatDuration(65_000L))
    assertEquals("1:01:05", ShareHelper.formatDuration(3_665_000L))
  }
}
