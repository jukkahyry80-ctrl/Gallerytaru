package com.example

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
  fun `share helper date formatting handles zero and valid timestamps`() {
    assertEquals("", ShareHelper.formatPhotoDate(0L))
    assertEquals("", ShareHelper.formatPhotoDateTime(-1L))
    assertTrue(ShareHelper.formatPhotoDate(1700000000L).isNotBlank())
    assertTrue(ShareHelper.formatPhotoDateTime(1700000000L).isNotBlank())
  }
}
