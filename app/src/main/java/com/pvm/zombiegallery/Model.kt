package com.pvm.zombiegallery

import java.io.File

data class MediaItem(
    val path: String,
    val name: String,
    val dateMs: Long,
    val size: Long,
    val isVideo: Boolean
) {
    val dir: String get() = File(path).parent ?: ""
    val isGif: Boolean get() = path.endsWith(".gif", ignoreCase = true)
}

data class FolderItem(
    val dir: String,
    val name: String,
    val count: Int,
    val cover: MediaItem,
    val hidden: Boolean
)

sealed class Row {
    class Header(val title: String) : Row()
    class Media(val m: MediaItem) : Row()
    class Folder(val f: FolderItem) : Row()
}
