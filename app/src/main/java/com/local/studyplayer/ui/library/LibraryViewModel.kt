package com.local.studyplayer.ui.library

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.local.studyplayer.StudyPlayerApp
import com.local.studyplayer.data.model.FolderEntry
import com.local.studyplayer.data.model.SavedSafFolder
import com.local.studyplayer.data.model.VideoItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LibraryTab(val title: String) {
    SAF_FOLDERS("我的目录"),
    DEVICE_FOLDERS("手机目录"),
    VOCAB_BOOK("生词本")
}

data class SafBreadcrumb(
    val documentId: String?,
    val title: String
)

data class LibraryUiState(
    val activeTab: LibraryTab = LibraryTab.SAF_FOLDERS,
    val searchQuery: String = "",
    val onlyFavorites: Boolean = false,
    val favoriteVideoIds: Set<String> = emptySet(),

    // SAF mode state
    val savedSafFolders: List<SavedSafFolder> = emptyList(),
    val selectedSafRoot: SavedSafFolder? = null,
    val safBreadcrumbs: List<SafBreadcrumb> = emptyList(),
    val safSubfolders: List<FolderEntry> = emptyList(),
    val safVideos: List<VideoItem> = emptyList(),
    val isLoadingSaf: Boolean = false,
    val safError: String? = null,

    // MediaStore mode state
    val hasMediaPermission: Boolean = false,
    val deviceFolders: List<FolderEntry> = emptyList(),
    val selectedDeviceFolder: FolderEntry? = null,
    val deviceVideosByFolder: Map<String, List<VideoItem>> = emptyMap(),
    val allDeviceVideos: List<VideoItem> = emptyList(),
    val isLoadingDevice: Boolean = false,
    val deviceError: String? = null
)

class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as StudyPlayerApp
    private val repository = app.videoRepository
    private val prefs = app.preferencesStore

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    init {
        val saved = prefs.getSavedSafFolders()
        val favorites = prefs.getFavoriteVideoIds()
        _uiState.update {
            it.copy(
                savedSafFolders = saved,
                favoriteVideoIds = favorites
            )
        }
        // Auto-open the most recently added SAF folder if one exists
        saved.firstOrNull()?.let { first ->
            openSafRoot(first)
        }
    }

    fun selectTab(tab: LibraryTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == LibraryTab.DEVICE_FOLDERS && _uiState.value.hasMediaPermission && _uiState.value.deviceFolders.isEmpty()) {
            refreshDeviceVideos()
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun toggleFavoritesFilter() {
        _uiState.update { it.copy(onlyFavorites = !it.onlyFavorites) }
    }

    fun refreshFavorites() {
        _uiState.update { it.copy(favoriteVideoIds = prefs.getFavoriteVideoIds()) }
    }

    fun toggleFavorite(videoId: String) {
        prefs.toggleFavoriteVideo(videoId)
        _uiState.update { it.copy(favoriteVideoIds = prefs.getFavoriteVideoIds()) }
    }

    fun onSafTreePicked(treeUri: Uri) {
        // Persist read+write permission so folder stays accessible and subtitle edits can sync back to disk
        val tookReadWrite = runCatching {
            app.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            true
        }.getOrDefault(false)
        if (!tookReadWrite) {
            runCatching {
                app.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        val displayName = repository.resolveTreeDisplayName(treeUri)
        val entry = SavedSafFolder(
            uriString = treeUri.toString(),
            displayName = displayName
        )
        prefs.addSafFolder(entry)
        val updated = prefs.getSavedSafFolders()
        _uiState.update {
            it.copy(
                activeTab = LibraryTab.SAF_FOLDERS,
                savedSafFolders = updated
            )
        }
        openSafRoot(entry)
    }

    fun removeSafFolder(folder: SavedSafFolder) {
        prefs.removeSafFolder(folder.uriString)
        val updated = prefs.getSavedSafFolders()
        val wasSelected = _uiState.value.selectedSafRoot?.uriString == folder.uriString
        _uiState.update {
            it.copy(
                savedSafFolders = updated,
                selectedSafRoot = if (wasSelected) null else it.selectedSafRoot,
                safBreadcrumbs = if (wasSelected) emptyList() else it.safBreadcrumbs,
                safSubfolders = if (wasSelected) emptyList() else it.safSubfolders,
                safVideos = if (wasSelected) emptyList() else it.safVideos
            )
        }
        if (wasSelected) {
            updated.firstOrNull()?.let { openSafRoot(it) }
        }
    }

    fun openSafRoot(folder: SavedSafFolder) {
        val rootCrumb = SafBreadcrumb(documentId = null, title = folder.displayName)
        _uiState.update {
            it.copy(
                selectedSafRoot = folder,
                safBreadcrumbs = listOf(rootCrumb),
                safError = null
            )
        }
        loadSafCurrentDirectory(folder, null, folder.displayName)
    }

    fun openSafSubfolder(subfolder: FolderEntry) {
        val root = _uiState.value.selectedSafRoot ?: return
        val newCrumbs = _uiState.value.safBreadcrumbs + SafBreadcrumb(
            documentId = subfolder.id,
            title = subfolder.name
        )
        _uiState.update { it.copy(safBreadcrumbs = newCrumbs, safError = null) }
        loadSafCurrentDirectory(root, subfolder.id, subfolder.name)
    }

    fun navigateSafBreadcrumb(index: Int) {
        val root = _uiState.value.selectedSafRoot ?: return
        val crumbs = _uiState.value.safBreadcrumbs
        if (index !in crumbs.indices) return
        val trimmed = crumbs.take(index + 1)
        val target = trimmed.last()
        _uiState.update { it.copy(safBreadcrumbs = trimmed, safError = null) }
        loadSafCurrentDirectory(root, target.documentId, target.title)
    }

    fun navigateBackInSaf(): Boolean {
        val crumbs = _uiState.value.safBreadcrumbs
        if (crumbs.size > 1) {
            navigateSafBreadcrumb(crumbs.lastIndex - 1)
            return true
        }
        return false
    }

    fun refreshSafCurrent() {
        val root = _uiState.value.selectedSafRoot ?: return
        val current = _uiState.value.safBreadcrumbs.lastOrNull()
        loadSafCurrentDirectory(root, current?.documentId, current?.title ?: root.displayName)
    }

    private fun loadSafCurrentDirectory(root: SavedSafFolder, docId: String?, displayName: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingSaf = true, safError = null) }
            try {
                val listing = repository.listSafDirectory(
                    treeUri = Uri.parse(root.uriString),
                    parentDocumentId = docId,
                    folderDisplayName = displayName
                )
                _uiState.update {
                    it.copy(
                        safSubfolders = listing.subfolders,
                        safVideos = listing.videos,
                        isLoadingSaf = false
                    )
                }
            } catch (e: SecurityException) {
                _uiState.update {
                    it.copy(
                        isLoadingSaf = false,
                        safError = "该目录授权已失效，请重新点击右上角「添加目录」授权。"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingSaf = false,
                        safError = "读取目录失败：${e.localizedMessage ?: "未知错误"}"
                    )
                }
            }
        }
    }

    fun onMediaPermissionUpdated(granted: Boolean) {
        _uiState.update { it.copy(hasMediaPermission = granted) }
        if (granted) {
            refreshDeviceVideos()
        }
    }

    fun refreshDeviceVideos() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingDevice = true, deviceError = null) }
            try {
                val result = repository.scanMediaStoreVideos()
                _uiState.update { current ->
                    val stillExists = current.selectedDeviceFolder?.let { sel ->
                        result.folders.firstOrNull { it.id == sel.id }
                    }
                    current.copy(
                        deviceFolders = result.folders,
                        deviceVideosByFolder = result.videosByFolderId,
                        allDeviceVideos = result.allVideos,
                        selectedDeviceFolder = stillExists,
                        isLoadingDevice = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingDevice = false,
                        deviceError = "扫描手机视频失败：${e.localizedMessage ?: "未知错误"}"
                    )
                }
            }
        }
    }

    fun openDeviceFolder(folder: FolderEntry) {
        _uiState.update { it.copy(selectedDeviceFolder = folder) }
    }

    fun closeDeviceFolder() {
        _uiState.update { it.copy(selectedDeviceFolder = null) }
    }

    fun getSavedPosition(videoId: String): Long = prefs.getPlaybackPosition(videoId)
}
