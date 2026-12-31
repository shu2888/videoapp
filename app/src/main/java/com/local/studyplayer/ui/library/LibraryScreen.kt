package com.local.studyplayer.ui.library

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.local.studyplayer.StudyPlayerApp
import com.local.studyplayer.data.media.VideoThumbnailInfo
import com.local.studyplayer.data.model.FolderEntry
import com.local.studyplayer.data.model.SavedSafFolder
import com.local.studyplayer.data.model.SubtitleSourceType
import com.local.studyplayer.data.model.VideoItem
import com.local.studyplayer.ui.common.FormatUtils
import com.local.studyplayer.ui.theme.AppColors
import com.local.studyplayer.ui.vocab.VocabBookContent
import com.local.studyplayer.ui.vocab.VocabViewModel

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    vocabViewModel: VocabViewModel,
    onVideoClick: (video: VideoItem, playlist: List<VideoItem>) -> Unit,
    onStartVocabReview: () -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val vocabUiState by vocabViewModel.uiState.collectAsState()
    var showSearch by remember { mutableStateOf(false) }

    val requiredPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onMediaPermissionUpdated(granted)
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.onSafTreePicked(uri)
        }
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            requiredPermission
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.onMediaPermissionUpdated(granted)
        viewModel.refreshFavorites()
    }

    // Handle back button when inside nested folders
    BackHandler(
        enabled = (uiState.activeTab == LibraryTab.SAF_FOLDERS && uiState.safBreadcrumbs.size > 1) ||
            (uiState.activeTab == LibraryTab.DEVICE_FOLDERS && uiState.selectedDeviceFolder != null)
    ) {
        if (uiState.activeTab == LibraryTab.SAF_FOLDERS) {
            viewModel.navigateBackInSaf()
        } else {
            viewModel.closeDeviceFolder()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background)
            .statusBarsPadding()
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "本地影听",
                    color = AppColors.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "本地目录视频 · 双语字幕精听",
                    color = AppColors.TextTertiary,
                    fontSize = 12.sp
                )
            }

            IconButton(onClick = { showSearch = !showSearch; if (!showSearch) viewModel.setSearchQuery("") }) {
                Icon(
                    imageVector = if (showSearch) Icons.Rounded.Close else Icons.Outlined.Search,
                    contentDescription = "搜索",
                    tint = AppColors.TextPrimary
                )
            }

            IconButton(
                onClick = { viewModel.toggleFavoritesFilter() }
            ) {
                Icon(
                    imageVector = if (uiState.onlyFavorites) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = "仅看收藏",
                    tint = if (uiState.onlyFavorites) AppColors.FavoriteRed else AppColors.TextPrimary
                )
            }

            // Add SAF directory button
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(AppColors.SurfaceElevated)
                    .clickable { folderPickerLauncher.launch(null) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.CreateNewFolder,
                    contentDescription = "添加目录",
                    tint = AppColors.TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "选目录",
                    color = AppColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Expandable search bar
        AnimatedVisibility(visible = showSearch) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::setSearchQuery,
                placeholder = { Text("搜索当前列表视频名称...", color = AppColors.TextTertiary, fontSize = 14.sp) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AppColors.Accent,
                    unfocusedBorderColor = AppColors.Divider,
                    focusedTextColor = AppColors.TextPrimary,
                    unfocusedTextColor = AppColors.TextPrimary,
                    cursorColor = AppColors.Accent,
                    focusedContainerColor = AppColors.Surface,
                    unfocusedContainerColor = AppColors.Surface
                )
            )
        }

        // Tab Switcher: 我的目录 (SAF) vs 手机目录 (MediaStore) vs 生词本 (Ebbinghaus)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(AppColors.Surface)
                .padding(4.dp)
        ) {
            LibraryTab.entries.forEach { tab ->
                val selected = uiState.activeTab == tab
                val dueCount = if (tab == LibraryTab.VOCAB_BOOK) vocabUiState.dueCount else 0
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) AppColors.SurfaceElevated else Color.Transparent)
                        .clickable {
                            viewModel.selectTab(tab)
                            if (tab == LibraryTab.DEVICE_FOLDERS && !uiState.hasMediaPermission) {
                                permissionLauncher.launch(requiredPermission)
                            } else if (tab == LibraryTab.VOCAB_BOOK) {
                                vocabViewModel.refreshClock()
                            }
                        }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = tab.title,
                            color = if (selected) AppColors.TextPrimary else AppColors.TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                        if (dueCount > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(AppColors.SubtitleTag.copy(alpha = 0.22f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = if (dueCount > 99) "99+" else dueCount.toString(),
                                    color = AppColors.SubtitleTag,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Body content
        when (uiState.activeTab) {
            LibraryTab.SAF_FOLDERS -> SafLibraryContent(
                uiState = uiState,
                onPickFolder = { folderPickerLauncher.launch(null) },
                onSelectRoot = viewModel::openSafRoot,
                onRemoveRoot = viewModel::removeSafFolder,
                onOpenSubfolder = viewModel::openSafSubfolder,
                onBreadcrumbClick = viewModel::navigateSafBreadcrumb,
                onRefresh = viewModel::refreshSafCurrent,
                onVideoClick = onVideoClick,
                onToggleFavorite = viewModel::toggleFavorite,
                getSavedPos = viewModel::getSavedPosition
            )

            LibraryTab.DEVICE_FOLDERS -> DeviceLibraryContent(
                uiState = uiState,
                onRequestPermission = { permissionLauncher.launch(requiredPermission) },
                onRefresh = viewModel::refreshDeviceVideos,
                onOpenFolder = viewModel::openDeviceFolder,
                onCloseFolder = viewModel::closeDeviceFolder,
                onPickSafFolder = { folderPickerLauncher.launch(null) },
                onVideoClick = onVideoClick,
                onToggleFavorite = viewModel::toggleFavorite,
                getSavedPos = viewModel::getSavedPosition
            )

            LibraryTab.VOCAB_BOOK -> VocabBookContent(
                viewModel = vocabViewModel,
                onStartReview = onStartVocabReview
            )
        }
    }
}

@Composable
private fun SafLibraryContent(
    uiState: LibraryUiState,
    onPickFolder: () -> Unit,
    onSelectRoot: (SavedSafFolder) -> Unit,
    onRemoveRoot: (SavedSafFolder) -> Unit,
    onOpenSubfolder: (FolderEntry) -> Unit,
    onBreadcrumbClick: (Int) -> Unit,
    onRefresh: () -> Unit,
    onVideoClick: (VideoItem, List<VideoItem>) -> Unit,
    onToggleFavorite: (String) -> Unit,
    getSavedPos: (String) -> Long
) {
    if (uiState.savedSafFolders.isEmpty()) {
        EmptyStateCard(
            title = "还没有添加本地学习目录",
            description = "点击下方按钮选择手机里的视频文件夹（例如 Movies / Download / 英语视频）。\n\n通过目录授权，App 可自动读取同目录下的 .srt / .vtt / .ass 外挂中英字幕，并永久记住该目录。",
            buttonText = "选择手机目录",
            onButtonClick = onPickFolder
        )
        return
    }

    // Saved SAF folder chips bar
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        uiState.savedSafFolders.forEach { folder ->
            val isSelected = uiState.selectedSafRoot?.uriString == folder.uriString
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (isSelected) AppColors.TextPrimary else AppColors.Surface)
                    .border(
                        width = 1.dp,
                        color = if (isSelected) AppColors.TextPrimary else AppColors.Divider,
                        shape = RoundedCornerShape(18.dp)
                    )
                    .clickable { onSelectRoot(folder) }
                    .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.FolderOpen,
                    contentDescription = null,
                    tint = if (isSelected) AppColors.Background else AppColors.TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = folder.displayName,
                    color = if (isSelected) AppColors.Background else AppColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "移除目录",
                    tint = if (isSelected) AppColors.Background.copy(alpha = 0.7f) else AppColors.TextTertiary,
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .clickable { onRemoveRoot(folder) }
                        .padding(1.dp)
                )
            }
        }
    }

    // Breadcrumb row + refresh
    if (uiState.safBreadcrumbs.isNotEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically
            ) {
                uiState.safBreadcrumbs.forEachIndexed { idx, crumb ->
                    val isLast = idx == uiState.safBreadcrumbs.lastIndex
                    Text(
                        text = crumb.title,
                        color = if (isLast) AppColors.TextPrimary else AppColors.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (isLast) FontWeight.Medium else FontWeight.Normal,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(enabled = !isLast) { onBreadcrumbClick(idx) }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                    if (!isLast) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = AppColors.TextTertiary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            IconButton(onClick = onRefresh, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = "刷新",
                    tint = AppColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }

    if (uiState.isLoadingSaf) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AppColors.TextPrimary, strokeWidth = 2.dp)
        }
        return
    }

    if (uiState.safError != null) {
        EmptyStateCard(
            title = "无法读取该目录",
            description = uiState.safError,
            buttonText = "重新选择目录",
            onButtonClick = onPickFolder
        )
        return
    }

    val filteredVideos = filterVideos(uiState.safVideos, uiState.searchQuery, uiState.onlyFavorites, uiState.favoriteVideoIds)

    if (uiState.safSubfolders.isEmpty() && filteredVideos.isEmpty()) {
        EmptyStateCard(
            title = if (uiState.onlyFavorites) "该目录暂无收藏视频" else "该目录暂无视频文件",
            description = "将 .mp4 / .mkv / .mov 视频及同名 .srt 字幕放入手机目录后点击刷新即可。",
            buttonText = "刷新目录",
            onButtonClick = onRefresh
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!uiState.onlyFavorites && uiState.searchQuery.isBlank()) {
            items(uiState.safSubfolders, key = { "sub_${it.id}" }) { folder ->
                SubfolderRow(folder = folder, onClick = { onOpenSubfolder(folder) })
            }
        }
        items(filteredVideos, key = { it.id }) { video ->
            VideoRowCard(
                video = video,
                isFavorite = video.id in uiState.favoriteVideoIds,
                savedPositionMs = getSavedPos(video.id),
                onClick = { onVideoClick(video, filteredVideos) },
                onToggleFavorite = { onToggleFavorite(video.id) }
            )
        }
        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun DeviceLibraryContent(
    uiState: LibraryUiState,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onOpenFolder: (FolderEntry) -> Unit,
    onCloseFolder: () -> Unit,
    onPickSafFolder: () -> Unit,
    onVideoClick: (VideoItem, List<VideoItem>) -> Unit,
    onToggleFavorite: (String) -> Unit,
    getSavedPos: (String) -> Long
) {
    if (!uiState.hasMediaPermission) {
        EmptyStateCard(
            title = "需要读取手机视频权限",
            description = "授予媒体视频读取权限后，可自动扫描手机内所有文件夹里的本地视频。如需自动加载同目录外挂 .srt 字幕，也可直接使用「我的目录」选择文件夹。",
            buttonText = "授予视频读取权限",
            onButtonClick = onRequestPermission
        )
        return
    }

    if (uiState.isLoadingDevice) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AppColors.TextPrimary, strokeWidth = 2.dp)
        }
        return
    }

    val selectedFolder = uiState.selectedDeviceFolder

    if (selectedFolder == null && uiState.searchQuery.isBlank() && !uiState.onlyFavorites) {
        // Show phone video directories
        if (uiState.deviceFolders.isEmpty()) {
            EmptyStateCard(
                title = "未扫描到手机本地视频",
                description = "手机相册或存储目录中未发现视频文件。",
                buttonText = "重新扫描",
                onButtonClick = onRefresh
            )
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AppColors.Surface)
                        .clickable { onPickSafFolder() }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Subtitles,
                        contentDescription = null,
                        tint = AppColors.SubtitleTag,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "提示：若需自动匹配同目录 .srt 字幕，建议用右上角「选目录」授权该文件夹",
                        color = AppColors.TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            items(uiState.deviceFolders, key = { it.id }) { folder ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(AppColors.Surface)
                        .clickable { onOpenFolder(folder) }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(AppColors.SurfaceElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Folder,
                            contentDescription = null,
                            tint = AppColors.TextPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = folder.name,
                            color = AppColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "${folder.path} · ${folder.videoCount} 个视频",
                            color = AppColors.TextTertiary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = AppColors.TextTertiary
                    )
                }
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    } else {
        // Show videos inside selected folder (or global search / favorites across all device videos)
        val baseList = if (selectedFolder != null) {
            uiState.deviceVideosByFolder[selectedFolder.id].orEmpty()
        } else {
            uiState.allDeviceVideos
        }
        val filtered = filterVideos(baseList, uiState.searchQuery, uiState.onlyFavorites, uiState.favoriteVideoIds)

        Column(modifier = Modifier.fillMaxSize()) {
            if (selectedFolder != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onCloseFolder) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回目录列表",
                            tint = AppColors.TextPrimary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedFolder.name,
                            color = AppColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "${filtered.size} 个视频",
                            color = AppColors.TextTertiary,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "刷新",
                            tint = AppColors.TextSecondary
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                EmptyStateCard(
                    title = "没有找到匹配的视频",
                    description = "试试清空搜索关键词或取消收藏筛选。",
                    buttonText = "刷新列表",
                    onButtonClick = onRefresh
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { video ->
                        VideoRowCard(
                            video = video,
                            isFavorite = video.id in uiState.favoriteVideoIds,
                            savedPositionMs = getSavedPos(video.id),
                            onClick = { onVideoClick(video, filtered) },
                            onToggleFavorite = { onToggleFavorite(video.id) }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(24.dp)) }
                }
            }
        }
    }
}

@Composable
private fun SubfolderRow(folder: FolderEntry, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AppColors.Surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.Folder,
            contentDescription = null,
            tint = AppColors.Accent,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = folder.name,
            color = AppColors.TextPrimary,
            fontSize = 15.sp,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = AppColors.TextTertiary
        )
    }
}

@Composable
private fun VideoRowCard(
    video: VideoItem,
    isFavorite: Boolean,
    savedPositionMs: Long,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val app = LocalContext.current.applicationContext as StudyPlayerApp
    var thumbInfo by remember(video.uri) { mutableStateOf<VideoThumbnailInfo?>(app.thumbnailLoader.getCached(video.uri)) }

    LaunchedEffect(video.uri) {
        if (thumbInfo == null) {
            thumbInfo = app.thumbnailLoader.load(video.uri, isMediaStore = !video.isFromSaf)
        }
    }

    val effectiveDuration = if (video.durationMs > 0L) video.durationMs else (thumbInfo?.durationMs ?: 0L)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AppColors.Surface)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 16:9 Thumbnail preview
        Box(
            modifier = Modifier
                .width(118.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(9.dp))
                .background(AppColors.PureBlack),
            contentAlignment = Alignment.Center
        ) {
            val bmp = thumbInfo?.bitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Movie,
                    contentDescription = null,
                    tint = AppColors.TextTertiary,
                    modifier = Modifier.size(26.dp)
                )
            }

            // Subtle play overlay badge
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Duration pill
            if (effectiveDuration > 0L) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = FormatUtils.formatDuration(effectiveDuration),
                        color = Color.White,
                        fontSize = 10.sp
                    )
                }
            }

            // Resume progress bar at bottom of thumbnail
            if (effectiveDuration > 0L && savedPositionMs > 2000L) {
                val fraction = (savedPositionMs.toFloat() / effectiveDuration.toFloat()).coerceIn(0.05f, 1f)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .background(Color.White.copy(alpha = 0.2f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(2.5.dp)
                            .background(AppColors.Accent)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title,
                color = AppColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 20.sp
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Matched subtitle badge
                val sub = video.matchedSubtitle
                if (sub != null) {
                    val label = when (sub.sourceType) {
                        SubtitleSourceType.EXTERNAL_DUAL_FILES -> "双语双字幕"
                        SubtitleSourceType.EXTERNAL_BILINGUAL -> "已匹配字幕"
                        else -> "外挂字幕"
                    }
                    Text(
                        text = label,
                        color = AppColors.SubtitleTag,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(AppColors.SubtitleTag.copy(alpha = 0.14f))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }

                val sizeText = FormatUtils.formatFileSize(video.sizeBytes)
                if (sizeText.isNotBlank()) {
                    Text(
                        text = sizeText,
                        color = AppColors.TextTertiary,
                        fontSize = 11.sp
                    )
                }

                if (savedPositionMs > 2000L) {
                    Text(
                        text = "上次看到 ${FormatUtils.formatDuration(savedPositionMs)}",
                        color = AppColors.Accent,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        IconButton(onClick = onToggleFavorite, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = "收藏",
                tint = if (isFavorite) AppColors.FavoriteRed else AppColors.TextTertiary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun EmptyStateCard(
    title: String,
    description: String,
    buttonText: String,
    onButtonClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(AppColors.Surface)
                .padding(horizontal = 24.dp, vertical = 28.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.FolderOpen,
                contentDescription = null,
                tint = AppColors.TextSecondary,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                color = AppColors.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = description,
                color = AppColors.TextSecondary,
                fontSize = 13.sp,
                lineHeight = 20.sp
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onButtonClick,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppColors.TextPrimary,
                    contentColor = AppColors.Background
                )
            ) {
                Text(text = buttonText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        }
    }
}

private fun filterVideos(
    videos: List<VideoItem>,
    query: String,
    onlyFavorites: Boolean,
    favoriteIds: Set<String>
): List<VideoItem> {
    val trimmed = query.trim().lowercase()
    return videos.filter { video ->
        val matchesFav = !onlyFavorites || video.id in favoriteIds
        val matchesQuery = trimmed.isEmpty() ||
            video.title.lowercase().contains(trimmed) ||
            video.fileName.lowercase().contains(trimmed)
        matchesFav && matchesQuery
    }
}
