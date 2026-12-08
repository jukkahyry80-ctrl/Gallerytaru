package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.DevicePhoto
import com.example.data.GalleryDateGrouper
import com.example.data.PreviewMode
import com.example.ui.GalleryPermissionState
import com.example.ui.GalleryPermissions
import com.example.ui.GalleryViewModel
import com.example.ui.components.CardsGalleryView
import com.example.ui.components.EmptyGalleryView
import com.example.ui.components.FilmstripGalleryView
import com.example.ui.components.FullscreenViewerOverlay
import com.example.ui.components.GalleryTopBar
import com.example.ui.components.GridGalleryView
import com.example.ui.components.MosaicGalleryView
import com.example.ui.components.PartialAccessBanner
import com.example.ui.components.PermissionRequestView
import com.example.ui.components.PreviewModeSelector
import com.example.util.DeleteStepResult
import com.example.util.MediaDeleteHelper
import com.example.util.ShareHelper
import kotlinx.coroutines.launch

@Composable
fun GalleryScreen(
    viewModel: GalleryViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = context as? Activity
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var hasPromptedOnce by remember { mutableStateOf(false) }
    var pendingConfirmDeleteItems by remember { mutableStateOf<List<DevicePhoto>?>(null) }
    var pendingApproval by remember { mutableStateOf<DeleteStepResult.NeedsSystemApproval?>(null) }
    var pendingLegacyWriteItems by remember { mutableStateOf<List<DevicePhoto>>(emptyList()) }
    var pendingDeleteBatchKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        hasPromptedOnce = true
        viewModel.refreshPermissionAndPhotos()
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        viewModel.onPickedFallbackPhotos(uris)
    }

    val shareChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.onReturnedFromShare()
    }

    fun launchSelectionShare(items: List<DevicePhoto>) {
        if (items.isEmpty()) return
        val chooser = ShareHelper.buildShareChooserIntent(context, items)
        if (chooser == null) {
            Toast.makeText(
                context,
                context.getString(R.string.share_error_message),
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        viewModel.markShareInitiatedFromSelection()
        runCatching {
            shareChooserLauncher.launch(chooser)
        }.onFailure {
            viewModel.cancelPendingShareClear()
            Toast.makeText(
                context,
                context.getString(R.string.share_error_message),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun showDeleteMessage(message: String) {
        coroutineScope.launch {
            snackbarHostState.showSnackbar(message)
        }
    }

    lateinit var launchSystemDeleteIntent: (DeleteStepResult.NeedsSystemApproval) -> Unit
    lateinit var launchLegacyWritePermission: (List<DevicePhoto>) -> Unit

    fun handleDeleteStepResult(result: DeleteStepResult, batchKeys: Set<String>) {
        when (result) {
            is DeleteStepResult.NeedsSystemApproval -> {
                pendingApproval = result
                launchSystemDeleteIntent(result)
            }
            is DeleteStepResult.Completed -> {
                pendingDeleteBatchKeys = emptySet()
                if (result.deletedCount > 0) {
                    viewModel.onMediaDeleted(batchKeys)
                    val msg = if (result.deletedCount == 1) {
                        context.getString(R.string.delete_success_single)
                    } else {
                        context.getString(R.string.delete_success_multiple, result.deletedCount)
                    }
                    showDeleteMessage(msg)
                } else {
                    showDeleteMessage(context.getString(R.string.delete_error_message))
                }
            }
            is DeleteStepResult.NeedsLegacyWritePermission -> {
                launchLegacyWritePermission(result.items)
            }
            DeleteStepResult.RequiresMediaAccess -> {
                pendingDeleteBatchKeys = emptySet()
                showDeleteMessage(context.getString(R.string.delete_requires_permission))
            }
            DeleteStepResult.Failed -> {
                pendingDeleteBatchKeys = emptySet()
                showDeleteMessage(context.getString(R.string.delete_error_message))
            }
        }
    }

    fun executeDelete(items: List<DevicePhoto>) {
        if (items.isEmpty()) return
        val batchKeys = items.mapTo(HashSet()) { it.uniqueKey }
        pendingDeleteBatchKeys = batchKeys
        coroutineScope.launch {
            val result = MediaDeleteHelper.startDelete(context, items)
            handleDeleteStepResult(result, batchKeys)
        }
    }

    fun requestDelete(items: List<DevicePhoto>) {
        if (items.isEmpty()) return
        if (MediaDeleteHelper.needsInAppConfirmation()) {
            pendingConfirmDeleteItems = items
        } else {
            executeDelete(items)
        }
    }

    val deleteIntentSenderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val approval = pendingApproval
        pendingApproval = null
        if (activityResult.resultCode == Activity.RESULT_OK && approval != null) {
            if (approval.isSingleStepBatch) {
                val deletedKeys = approval.targetItems.mapTo(HashSet()) { it.uniqueKey }
                val deletedCount = approval.targetItems.size
                pendingDeleteBatchKeys = emptySet()
                viewModel.onMediaDeleted(deletedKeys)
                val msg = if (deletedCount == 1) {
                    context.getString(R.string.delete_success_single)
                } else {
                    context.getString(R.string.delete_success_multiple, deletedCount)
                }
                showDeleteMessage(msg)
            } else {
                val batchKeys = pendingDeleteBatchKeys
                coroutineScope.launch {
                    val next = MediaDeleteHelper.continueApi29DeleteAfterApproval(
                        context = context,
                        remainingItems = approval.targetItems,
                        deletedSoFar = approval.deletedSoFar
                    )
                    handleDeleteStepResult(next, batchKeys)
                }
            }
        } else {
            pendingDeleteBatchKeys = emptySet()
        }
    }

    val legacyWritePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val itemsToDelete = pendingLegacyWriteItems
        pendingLegacyWriteItems = emptyList()
        if (granted && itemsToDelete.isNotEmpty()) {
            executeDelete(itemsToDelete)
        } else {
            pendingDeleteBatchKeys = emptySet()
            if (!granted) {
                showDeleteMessage(context.getString(R.string.delete_requires_permission))
            }
        }
    }

    launchSystemDeleteIntent = { approval ->
        deleteIntentSenderLauncher.launch(
            IntentSenderRequest.Builder(approval.intentSender).build()
        )
    }

    launchLegacyWritePermission = { items ->
        pendingLegacyWriteItems = items
        legacyWritePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }

    // Request photo and video access automatically on initial launch if not yet granted
    LaunchedEffect(Unit) {
        if (uiState.permissionState == GalleryPermissionState.DENIED && !hasPromptedOnce) {
            hasPromptedOnce = true
            permissionLauncher.launch(GalleryPermissions.requiredPermissions())
        }
    }

    // Refresh media/permissions and clear pending post-share selection when returning to the app
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Back press clears selection mode when active (if fullscreen viewer is not open)
    BackHandler(enabled = uiState.isSelectionMode && uiState.viewerPhotoIndex == null) {
        viewModel.clearSelection()
    }

    val mediaList = uiState.displayedPhotos
    val dateSections = remember(mediaList) { GalleryDateGrouper.groupByDate(mediaList) }
    val photoCount = remember(mediaList) { mediaList.count { !it.isVideo } }
    val videoCount = remember(mediaList) { mediaList.count { it.isVideo } }

    val shouldOpenSettings = remember(uiState.permissionState, hasPromptedOnce, activity) {
        uiState.permissionState == GalleryPermissionState.DENIED &&
            hasPromptedOnce &&
            activity != null &&
            GalleryPermissions.requiredPermissions().none { perm ->
                ActivityCompat.shouldShowRequestPermissionRationale(activity, perm)
            }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                ) {
                    val activeFilmMedia = mediaList.getOrNull(uiState.activeFilmstripIndex)
                    val selectHint = stringResource(R.string.select_items_to_share_hint)
                    GalleryTopBar(
                        photoCount = photoCount,
                        videoCount = videoCount,
                        isSelectionMode = uiState.isSelectionMode,
                        selectedCount = uiState.selectedPhotoKeys.size,
                        onSelectModeClick = { viewModel.enterSelectionMode() },
                        onSelectAllClick = { viewModel.selectAllPhotos() },
                        onClearSelectionClick = { viewModel.clearSelection() },
                        onTopBarShareClick = {
                            when {
                                uiState.isSelectionMode -> {
                                    launchSelectionShare(uiState.selectedPhotos)
                                }
                                uiState.selectedMode == PreviewMode.FILMSTRIP && activeFilmMedia != null -> {
                                    ShareHelper.sharePhotos(context, listOf(activeFilmMedia))
                                }
                                mediaList.size == 1 -> {
                                    ShareHelper.sharePhotos(context, mediaList)
                                }
                                mediaList.isNotEmpty() -> {
                                    viewModel.enterSelectionMode()
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(selectHint)
                                    }
                                }
                            }
                        },
                        onDeleteSelectedClick = {
                            requestDelete(uiState.selectedPhotos)
                        },
                        onRefreshClick = { viewModel.refreshPermissionAndPhotos() }
                    )

                    if (mediaList.isNotEmpty()) {
                        PreviewModeSelector(
                            selectedMode = uiState.selectedMode,
                            onModeSelected = { mode -> viewModel.onPreviewModeSelected(mode) }
                        )
                    }

                    if (uiState.permissionState == GalleryPermissionState.PARTIAL_ACCESS && mediaList.isNotEmpty()) {
                        PartialAccessBanner(
                            onManageAccessClick = {
                                permissionLauncher.launch(GalleryPermissions.requiredPermissions())
                            }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                when {
                    uiState.isLoading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    uiState.permissionState == GalleryPermissionState.DENIED && mediaList.isEmpty() -> {
                        PermissionRequestView(
                            shouldOpenSettings = shouldOpenSettings,
                            onRequestPermission = {
                                permissionLauncher.launch(GalleryPermissions.requiredPermissions())
                            },
                            onOpenSettings = {
                                val intent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                )
                                context.startActivity(intent)
                            },
                            onPickPhotosFallback = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            modifier = Modifier.navigationBarsPadding()
                        )
                    }

                    mediaList.isEmpty() -> {
                        EmptyGalleryView(
                            onPickPhotos = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            onRefresh = { viewModel.refreshPermissionAndPhotos() },
                            modifier = Modifier.navigationBarsPadding()
                        )
                    }

                    else -> {
                        val bottomContentPad = innerPadding.calculateBottomPadding() +
                            if (uiState.isSelectionMode && uiState.selectedPhotoKeys.isNotEmpty()) 88.dp else 0.dp

                        AnimatedContent(
                            targetState = uiState.selectedMode,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "preview_mode_switch"
                        ) { mode ->
                            when (mode) {
                                PreviewMode.GRID -> {
                                    GridGalleryView(
                                        photos = mediaList,
                                        sections = dateSections,
                                        isSelectionMode = uiState.isSelectionMode,
                                        selectedPhotoKeys = uiState.selectedPhotoKeys,
                                        bottomPadding = bottomContentPad,
                                        onPhotoClick = viewModel::onPhotoTapped,
                                        onPhotoLongClick = viewModel::onPhotoLongPressed
                                    )
                                }

                                PreviewMode.MOSAIC -> {
                                    MosaicGalleryView(
                                        photos = mediaList,
                                        sections = dateSections,
                                        isSelectionMode = uiState.isSelectionMode,
                                        selectedPhotoKeys = uiState.selectedPhotoKeys,
                                        bottomPadding = bottomContentPad,
                                        onPhotoClick = viewModel::onPhotoTapped,
                                        onPhotoLongClick = viewModel::onPhotoLongPressed
                                    )
                                }

                                PreviewMode.CARDS -> {
                                    CardsGalleryView(
                                        photos = mediaList,
                                        sections = dateSections,
                                        isSelectionMode = uiState.isSelectionMode,
                                        selectedPhotoKeys = uiState.selectedPhotoKeys,
                                        bottomPadding = bottomContentPad,
                                        onPhotoClick = viewModel::onPhotoTapped,
                                        onPhotoLongClick = viewModel::onPhotoLongPressed,
                                        onSharePhoto = { media ->
                                            ShareHelper.sharePhotos(context, listOf(media))
                                        },
                                        onDeletePhoto = { media ->
                                            requestDelete(listOf(media))
                                        }
                                    )
                                }

                                PreviewMode.FILMSTRIP -> {
                                    FilmstripGalleryView(
                                        photos = mediaList,
                                        sections = dateSections,
                                        activeIndex = uiState.activeFilmstripIndex,
                                        isSelectionMode = uiState.isSelectionMode,
                                        selectedPhotoKeys = uiState.selectedPhotoKeys,
                                        bottomPadding = bottomContentPad,
                                        onSelectFilmstripIndex = viewModel::setActiveFilmstripIndex,
                                        onOpenHeroFullscreen = viewModel::openViewer,
                                        onPhotoLongClick = viewModel::onPhotoLongPressed,
                                        onSharePhoto = { media ->
                                            ShareHelper.sharePhotos(context, listOf(media))
                                        },
                                        onDeletePhoto = { media ->
                                            requestDelete(listOf(media))
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating multi-select Share & Delete action bar at the bottom
        AnimatedVisibility(
            visible = uiState.isSelectionMode &&
                uiState.selectedPhotoKeys.isNotEmpty() &&
                uiState.viewerPhotoIndex == null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExtendedFloatingActionButton(
                    onClick = { requestDelete(uiState.selectedPhotos) },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .testTag("floating_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            R.string.action_delete_count,
                            uiState.selectedPhotoKeys.size
                        ),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                ExtendedFloatingActionButton(
                    onClick = { launchSelectionShare(uiState.selectedPhotos) },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .testTag("floating_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            R.string.action_share_count,
                            uiState.selectedPhotoKeys.size
                        ),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        // Fullscreen swipeable photo/video viewer overlay
        val viewerIndex = uiState.viewerPhotoIndex
        AnimatedVisibility(
            visible = viewerIndex != null && mediaList.isNotEmpty(),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            if (viewerIndex != null && mediaList.isNotEmpty()) {
                FullscreenViewerOverlay(
                    photos = mediaList,
                    initialIndex = viewerIndex,
                    showDetailsSheet = uiState.showPhotoDetailsSheet,
                    onToggleDetails = { show -> viewModel.setShowPhotoDetails(show) },
                    onSharePhoto = { media -> ShareHelper.sharePhotos(context, listOf(media)) },
                    onDeletePhoto = { media -> requestDelete(listOf(media)) },
                    onDismiss = { viewModel.closeViewer() }
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    bottom = when {
                        uiState.viewerPhotoIndex != null -> 88.dp
                        uiState.isSelectionMode && uiState.selectedPhotoKeys.isNotEmpty() -> 84.dp
                        else -> 12.dp
                    }
                )
        )

        val confirmItems = pendingConfirmDeleteItems
        if (confirmItems != null) {
            val titleText = if (confirmItems.size == 1) {
                stringResource(R.string.delete_confirm_title_single)
            } else {
                stringResource(R.string.delete_confirm_title_multiple, confirmItems.size)
            }
            AlertDialog(
                onDismissRequest = { pendingConfirmDeleteItems = null },
                title = {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.delete_confirm_body),
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pendingConfirmDeleteItems = null
                            executeDelete(confirmItems)
                        },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.testTag("confirm_delete_dialog_button")
                    ) {
                        Text(text = stringResource(R.string.action_delete))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { pendingConfirmDeleteItems = null },
                        modifier = Modifier.testTag("cancel_delete_dialog_button")
                    ) {
                        Text(text = stringResource(R.string.action_cancel))
                    }
                }
            )
        }
    }
}
