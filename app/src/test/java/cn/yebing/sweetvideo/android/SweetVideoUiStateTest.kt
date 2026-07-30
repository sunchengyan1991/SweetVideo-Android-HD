package cn.yebing.sweetvideo.android

import cn.yebing.sweetvideo.android.model.HOME_FOLDER_ID
import cn.yebing.sweetvideo.android.model.LibraryFolder
import cn.yebing.sweetvideo.android.model.VideoItem
import org.junit.Assert.assertEquals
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

    private fun state(selectedFolderId: String) = SweetVideoUiState(
        videos = videos,
        folders = listOf(secondUnit, lesson, root, firstUnit),
        selectedFolderId = selectedFolderId,
        isLoading = false
    )
}
