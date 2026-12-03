package com.example.util

import android.Manifest
import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.example.data.DevicePhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed class DeleteStepResult {
    data class NeedsSystemApproval(
        val intentSender: IntentSender,
        val targetItems: List<DevicePhoto>,
        val isSingleStepBatch: Boolean,
        val deletedSoFar: Int = 0
    ) : DeleteStepResult()

    data class Completed(val deletedCount: Int) : DeleteStepResult()

    data class NeedsLegacyWritePermission(val items: List<DevicePhoto>) : DeleteStepResult()

    data object RequiresMediaAccess : DeleteStepResult()

    data object Failed : DeleteStepResult()
}

object MediaDeleteHelper {

    fun needsInAppConfirmation(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.R

    suspend fun startDelete(
        context: Context,
        items: List<DevicePhoto>
    ): DeleteStepResult = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext DeleteStepResult.Completed(0)

        val mediaStoreItems = items.filter { it.contentUri.authority == MediaStore.AUTHORITY }
        if (mediaStoreItems.isEmpty()) {
            return@withContext DeleteStepResult.RequiresMediaAccess
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return@withContext runCatching {
                val pendingIntent = MediaStore.createDeleteRequest(
                    context.contentResolver,
                    mediaStoreItems.map { it.contentUri }
                )
                DeleteStepResult.NeedsSystemApproval(
                    intentSender = pendingIntent.intentSender,
                    targetItems = mediaStoreItems,
                    isSingleStepBatch = true
                )
            }.getOrElse {
                DeleteStepResult.Failed
            }
        }

        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
            return@withContext deleteOnApi29(context, mediaStoreItems, deletedSoFar = 0)
        }

        // Android 7-9 (API 24-28)
        val hasWritePermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasWritePermission) {
            return@withContext DeleteStepResult.NeedsLegacyWritePermission(mediaStoreItems)
        }

        var deleted = 0
        for (item in mediaStoreItems) {
            val rows = runCatching {
                context.contentResolver.delete(item.contentUri, null, null)
            }.getOrDefault(0)
            if (rows > 0) deleted++
        }
        if (deleted > 0) DeleteStepResult.Completed(deleted) else DeleteStepResult.Failed
    }

    suspend fun continueApi29DeleteAfterApproval(
        context: Context,
        remainingItems: List<DevicePhoto>,
        deletedSoFar: Int
    ): DeleteStepResult = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT != Build.VERSION_CODES.Q || remainingItems.isEmpty()) {
            return@withContext DeleteStepResult.Completed(deletedSoFar)
        }

        val current = remainingItems.first()
        val rows = runCatching {
            context.contentResolver.delete(current.contentUri, null, null)
        }.getOrDefault(0)

        val updatedCount = deletedSoFar + if (rows > 0) 1 else 0
        val rest = remainingItems.drop(1)
        if (rest.isEmpty()) {
            DeleteStepResult.Completed(updatedCount)
        } else {
            deleteOnApi29(context, rest, updatedCount)
        }
    }

    private fun deleteOnApi29(
        context: Context,
        items: List<DevicePhoto>,
        deletedSoFar: Int
    ): DeleteStepResult {
        var deleted = deletedSoFar
        for (index in items.indices) {
            val item = items[index]
            try {
                val rows = context.contentResolver.delete(item.contentUri, null, null)
                if (rows > 0) deleted++
            } catch (securityEx: SecurityException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    securityEx is RecoverableSecurityException
                ) {
                    return DeleteStepResult.NeedsSystemApproval(
                        intentSender = securityEx.userAction.actionIntent.intentSender,
                        targetItems = items.drop(index),
                        isSingleStepBatch = false,
                        deletedSoFar = deleted
                    )
                }
            }
        }
        return if (deleted > 0) DeleteStepResult.Completed(deleted) else DeleteStepResult.Failed
    }
}
