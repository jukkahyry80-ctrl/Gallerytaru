package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.util.ShareHelper

@Composable
fun GalleryScreen(
    viewModel: GalleryViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = context as? Activity

    var hasPromptedOnce by remember { mutableStateOf(false) }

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

    // Request photo access automatically on initial launch if not yet granted
    LaunchedEffect(Unit) {
        if (uiState.permissionState == GalleryPermissionState.DENIED && !hasPromptedOnce) {
            hasPromptedOnce = true
            permissionLauncher.launch(GalleryPermissions.requiredPermissions())
        }
    }

    // Refresh photos and permissions when returning from Settings or another app
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionAndPhotos()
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

    val photos = uiState.displayedPhotos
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
                    val activeFilmPhoto = photos.getOrNull(uiState.activeFilmstripIndex)
                    GalleryTopBar(
                        totalCount = photos.size,
                        isSelectionMode = uiState.isSelectionMode,
                        selectedCount = uiState.selectedPhotoIds.size,
                        showDirectShare = uiState.selectedMode == PreviewMode.FILMSTRIP && activeFilmPhoto != null,
                        onSelectModeClick = { viewModel.enterSelectionMode() },
                        onSelectAllClick = { viewModel.selectAllPhotos() },
                        onClearSelectionClick = { viewModel.clearSelection() },
                        onShareSelectedClick = {
                            if (uiState.isSelectionMode) {
                                ShareHelper.sharePhotos(context, uiState.selectedPhotos)
                            } else if (activeFilmPhoto != null) {
                                ShareHelper.sharePhotos(context, listOf(activeFilmPhoto))
                            }
                        },
                        onRefreshClick = { viewModel.refreshPermissionAndPhotos() }
                    )

                    if (photos.isNotEmpty()) {
                        PreviewModeSelector(
                            selectedMode = uiState.selectedMode,
                            onModeSelected = { mode -> viewModel.onPreviewModeSelected(mode) }
                        )
                    }

                    if (uiState.permissionState == GalleryPermissionState.PARTIAL_ACCESS && photos.isNotEmpty()) {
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

                    uiState.permissionState == GalleryPermissionState.DENIED && photos.isEmpty() -> {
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
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.navigationBarsPadding()
                        )
                    }

                    photos.isEmpty() -> {
                        EmptyGalleryView(
                            onPickPhotos = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onRefresh = { viewModel.refreshPermissionAndPhotos() },
                            modifier = Modifier.navigationBarsPadding()
                        )
                    }

                    else -> {
                        val bottomContentPad = innerPadding.calculateBottomPadding() +
                            if (uiState.isSelectionMode && uiState.selectedPhotoIds.isNotEmpty()) 84.dp else 0.dp

                        AnimatedContent(
                            targetState = uiState.selectedMode,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "preview_mode_switch"
                        ) { mode ->
                            when (mode) {
                                PreviewMode.GRID -> {
                                    GridGalleryView(
                                        photos = photos,
                                        isSelectionMode = uiState.isSelectionMode,
                                        selectedPhotoIds = uiState.selectedPhotoIds,
                                        bottomPadding = bottomContentPad,
                                        onPhotoClick = { index -> viewModel.onPhotoTapped(index) },
                                        onPhotoLongClick = { id -> viewModel.onPhotoLongPressed(id) }
                                    )
                                }

                                PreviewMode.MOSAIC -> {
                                    MosaicGalleryView(
                                        photos = photos,
                                        isSelectionMode = uiState.isSelectionMode,
                                        selectedPhotoIds = uiState.selectedPhotoIds,
                                        bottomPadding = bottomContentPad,
                                        onPhotoClick = { index -> viewModel.onPhotoTapped(index) },
                                        onPhotoLongClick = { id -> viewModel.onPhotoLongPressed(id) }
                                    )
                                }

                                PreviewMode.CARDS -> {
                                    CardsGalleryView(
                                        photos = photos,
                                        isSelectionMode = uiState.isSelectionMode,
                                        selectedPhotoIds = uiState.selectedPhotoIds,
                                        bottomPadding = bottomContentPad,
                                        onPhotoClick = { index -> viewModel.onPhotoTapped(index) },
                                        onPhotoLongClick = { id -> viewModel.onPhotoLongPressed(id) },
                                        onSharePhoto = { photo ->
                                            ShareHelper.sharePhotos(context, listOf(photo))
                                        }
                                    )
                                }

                                PreviewMode.FILMSTRIP -> {
                                    FilmstripGalleryView(
                                        photos = photos,
                                        activeIndex = uiState.activeFilmstripIndex,
                                        isSelectionMode = uiState.isSelectionMode,
                                        selectedPhotoIds = uiState.selectedPhotoIds,
                                        bottomPadding = bottomContentPad,
                                        onSelectFilmstripIndex = { index ->
                                            viewModel.setActiveFilmstripIndex(index)
                                        },
                                        onOpenHeroFullscreen = { index ->
                                            viewModel.openViewer(index)
                                        },
                                        onPhotoLongClick = { id -> viewModel.onPhotoLongPressed(id) },
                                        onSharePhoto = { photo ->
                                            ShareHelper.sharePhotos(context, listOf(photo))
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating multi-select Share bar at the bottom
        AnimatedVisibility(
            visible = uiState.isSelectionMode && uiState.selectedPhotoIds.isNotEmpty(),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
        ) {
            ExtendedFloatingActionButton(
                onClick = { ShareHelper.sharePhotos(context, uiState.selectedPhotos) },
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
                        uiState.selectedPhotoIds.size
                    ),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        // Fullscreen swipeable photo lightbox overlay
        val viewerIndex = uiState.viewerPhotoIndex
        AnimatedVisibility(
            visible = viewerIndex != null && photos.isNotEmpty(),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            if (viewerIndex != null && photos.isNotEmpty()) {
                FullscreenViewerOverlay(
                    photos = photos,
                    initialIndex = viewerIndex,
                    showDetailsSheet = uiState.showPhotoDetailsSheet,
                    onToggleDetails = { show -> viewModel.setShowPhotoDetails(show) },
                    onSharePhoto = { photo -> ShareHelper.sharePhotos(context, listOf(photo)) },
                    onDismiss = { viewModel.closeViewer() }
                )
            }
        }
    }
}
