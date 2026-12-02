package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.galleryDataStore: DataStore<Preferences> by preferencesDataStore(name = "gallery_preferences")

class GalleryPreferencesRepository(private val context: Context) {

    private val previewModeKey = stringPreferencesKey("preview_mode")

    val previewMode: Flow<PreviewMode> = context.galleryDataStore.data.map { preferences ->
        val raw = preferences[previewModeKey]
        PreviewMode.entries.firstOrNull { it.name == raw } ?: PreviewMode.MOSAIC
    }

    suspend fun setPreviewMode(mode: PreviewMode) {
        context.galleryDataStore.edit { preferences ->
            preferences[previewModeKey] = mode.name
        }
    }
}
