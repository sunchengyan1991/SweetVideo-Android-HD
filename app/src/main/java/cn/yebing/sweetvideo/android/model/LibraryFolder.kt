package cn.yebing.sweetvideo.android.model

import androidx.compose.runtime.Immutable

const val HOME_FOLDER_ID = "home"

@Immutable
data class LibraryFolder(
    val id: String,
    val name: String,
    val parentId: String? = null,
    val sourceUri: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val sortOrder: Long = createdAt
)
