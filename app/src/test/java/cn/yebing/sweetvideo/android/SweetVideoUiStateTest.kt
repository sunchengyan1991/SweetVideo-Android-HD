package cn.yebing.sweetvideo.android

import cn.yebing.sweetvideo.android.model.HOME_FOLDER_ID
import cn.yebing.sweetvideo.android.model.LibraryFolder
import cn.yebing.sweetvideo.android.model.VideoItem
import cn.yebing.sweetvideo.android.model.VideoSourceType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SweetVideoUiStateTest {
    private val root = LibraryFolder(
        id = "root",
        name = "课程",
        sortOrder = 10
    )
    private val firstUnit = LibraryFolder(
        id = "unit-1",
        name = "第一单元",
        parentId = root.id,
        sortOrder = 20
    )
    private val secondUnit = LibraryFolder(
        id = "unit-2",
        name = "第二单元",
        parentId = root.id,
        sortOrder = 30
    )
    private val lesson = LibraryFolder(
        id = "lesson",
        name = "第一课",
        parentId = firstUnit.id,
        sortOrder = 40
    )
    private val videos = listOf(
        VideoItem(uri = "parent.mp4", title = "课程说明", folderId = root.id),
        VideoItem(uri = "unit-1.mp4", title = "单元导读", folderId = firstUnit.id),
        VideoItem(
            uri = "lesson.mp4",
            title = "正式课程",
            folderId = lesson.id,
            thumbnailUrl = "https://example.com/lesson.jpg"
        )
    )

    @Test
    fun selectedFolderWithChildrenHidesItsDirectVideos() {
        val state = state(selectedFolderId = root.id)

        assertEquals(emptyList<String>(), state.visibleVideos.map(VideoItem::uri))
        assertEquals(3, state.videoCount(root.id))
    }

    @Test
    fun leafFolderShowsOnlyItsDirectVideos() {
        val state = state(selectedFolderId = lesson.id)

        assertEquals(listOf("lesson.mp4"), state.visibleVideos.map(VideoItem::uri))
    }

    @Test
    fun nestedFolderAlsoHidesVideosUntilItsChildIsSelected() {
        val state = state(selectedFolderId = firstUnit.id)

        assertEquals(emptyList<String>(), state.visibleVideos.map(VideoItem::uri))
    }

    @Test
    fun currentSubfoldersContainOnlyTheNextLevelInManualOrder() {
        val state = state(selectedFolderId = root.id)

        assertEquals(listOf(firstUnit, secondUnit), state.currentSubfolders)
    }

    @Test
    fun selectedFolderPathAndRootTabFollowNestedSelection() {
        val state = state(selectedFolderId = lesson.id)

        assertEquals(listOf(root, firstUnit, lesson), state.selectedFolderPath)
        assertEquals(root.id, state.selectedRootFolderId)
        assertEquals(firstUnit.id, state.selectedParentFolderId)
    }

    @Test
    fun homeStillShowsVideosFromEveryFolder() {
        val state = state(selectedFolderId = HOME_FOLDER_ID)

        assertEquals(videos.map(VideoItem::uri), state.visibleVideos.map(VideoItem::uri))
        assertEquals(HOME_FOLDER_ID, state.selectedRootFolderId)
    }

    @Test
    fun folderPreviewUsesAThumbnailFromNestedContent() {
        val state = state(selectedFolderId = root.id)

        assertEquals("lesson.mp4", state.folderPreviewVideo(firstUnit.id)?.uri)
        assertEquals(null, state.folderPreviewVideo(secondUnit.id))
    }

    @Test
    fun sidebarCountsAllDescendantVideosInOneSnapshot() {
        val data = buildFolderSidebarData(
            folders = listOf(secondUnit, lesson, root, firstUnit),
            videos = videos,
            sortMode = FolderSortMode.ADDED,
            ascending = true,
            expandedFolderIds = setOf(root.id, firstUnit.id)
        )

        assertEquals(3, data.videoCounts[HOME_FOLDER_ID])
        assertEquals(3, data.videoCounts[root.id])
        assertEquals(2, data.videoCounts[firstUnit.id])
        assertEquals(1, data.videoCounts[lesson.id])
        assertEquals(0, data.videoCounts[secondUnit.id])
        assertEquals(
            listOf(
                root.id to 0,
                firstUnit.id to 1,
                lesson.id to 2,
                secondUnit.id to 1
            ),
            data.tree.map { it.folder.id to it.depth }
        )
    }

    @Test
    fun sidebarCountSortReusesThePrecomputedCounts() {
        val data = buildFolderSidebarData(
            folders = listOf(secondUnit, lesson, root, firstUnit),
            videos = videos,
            sortMode = FolderSortMode.COUNT,
            ascending = true,
            expandedFolderIds = setOf(root.id)
        )

        assertEquals(
            listOf(secondUnit.id, firstUnit.id),
            data.tree.filter { it.depth == 1 }.map { it.folder.id }
        )
    }

    @Test
    fun sidebarStartsCollapsedAndOnlyShowsTopLevelFolders() {
        val data = buildFolderSidebarData(
            folders = listOf(secondUnit, lesson, root, firstUnit),
            videos = videos,
            sortMode = FolderSortMode.ADDED,
            ascending = true
        )

        assertEquals(listOf(root.id to 0), data.tree.map { it.folder.id to it.depth })
    }

    @Test
    fun selectingNestedFolderExpandsOnlyItsAncestorPath() {
        assertEquals(
            setOf(root.id, firstUnit.id, lesson.id),
            expandedFolderPathIds(
                folders = listOf(secondUnit, lesson, root, firstUnit),
                selectedFolderId = lesson.id
            )
        )
        assertEquals(
            setOf(root.id, secondUnit.id),
            expandedFolderPathIds(
                folders = listOf(secondUnit, lesson, root, firstUnit),
                selectedFolderId = secondUnit.id
            )
        )
    }

    @Test
    fun metadataProbeSelectionDoesNotStarveLaterFiles() {
        val ids = (1L..40L).toList()
        val firstBatch = selectBaiduMetadataProbeIds(ids, emptyMap(), limit = 30)
        val attempts = firstBatch.associateWith { 1 }
        val secondBatch = selectBaiduMetadataProbeIds(ids, attempts, limit = 30)

        assertEquals((1L..30L).toList(), firstBatch)
        assertTrue((31L..40L).all { it in secondBatch })
    }

    @Test
    fun cloudVideoWithResolutionStillRefreshesWhenItsThumbnailIsMissing() {
        val video = VideoItem(
            uri = "baidupan://file/42",
            title = "lesson.mp4",
            width = 1280,
            height = 720,
            sourceType = VideoSourceType.BAIDU_NETDISK,
            remoteFileId = 42
        )

        assertTrue(shouldRefreshBaiduVideoMetadata(video))
        assertTrue(
            shouldRefreshBaiduVideoMetadata(
                video.copy(thumbnailUrl = "https://expired.example.com/lesson.jpg")
            )
        )
        assertFalse(
            shouldRefreshBaiduVideoMetadata(
                video.copy(thumbnailSourceUri = "https://d.pcs.baidu.com/file/42")
            )
        )
    }

    @Test
    fun mountedVideoWithMetadataStillResolvesFreshThumbnailSource() {
        val video = VideoItem(
            uri = "webdav://file/stable",
            title = "lesson.mp4",
            durationMs = 60_000,
            width = 1920,
            height = 1080,
            sourceType = VideoSourceType.QUARK_TV,
            remoteAccountId = "sweetvideo-embedded-openlist-quark-tv",
            remotePath = "/lesson.mp4"
        )

        assertTrue(shouldRefreshWebDavVideoMetadata(video))
        assertFalse(
            shouldRefreshWebDavVideoMetadata(
                video.copy(thumbnailSourceUri = "https://cdn.example.com/lesson.mp4")
            )
        )
    }

    @Test
    fun cloudAudioDoesNotRequestVideoResolutionProbe() {
        val audio = VideoItem(
            uri = "baidupan://file/84",
            title = "lesson.mp3",
            sourceType = VideoSourceType.BAIDU_NETDISK,
            remoteFileId = 84,
            thumbnailSourceUri = "https://d.pcs.baidu.com/file/84"
        )

        assertTrue(audio.isAudioItem)
        assertFalse(shouldRefreshBaiduVideoMetadata(audio))
    }

    @Test
    fun sortLockBlocksEveryFolderMovePolicy() {
        assertFalse(canMoveFolders(SweetVideoUiState(folderSortLocked = true)))
        assertTrue(canMoveFolders(SweetVideoUiState(folderSortLocked = false)))
    }

    @Test
    fun backgroundImportKeepsExistingLibraryVisible() {
        val populated = SweetVideoUiState(
            videos = videos,
            folders = listOf(root),
            isLoading = true,
            isImporting = true
        )

        assertFalse(shouldShowLibraryLoadingSkeleton(populated))
        assertTrue(shouldShowLibraryLoadingSkeleton(SweetVideoUiState(isLoading = true)))
    }

    private fun state(selectedFolderId: String) = SweetVideoUiState(
        videos = videos,
        folders = listOf(secondUnit, lesson, root, firstUnit),
        selectedFolderId = selectedFolderId,
        isLoading = false
    )
}
