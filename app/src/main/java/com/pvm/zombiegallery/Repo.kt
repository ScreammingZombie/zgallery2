package com.pvm.zombiegallery

import android.content.Context
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import java.io.File

object Repo {

    // Lee todas las fotos y videos del telefono (no lista audio).
    @Suppress("DEPRECATION")
    fun loadAll(ctx: Context): List<MediaItem> {
        val out = ArrayList<MediaItem>()
        try {
            val proj = arrayOf(
                FileColumns.DATA,
                FileColumns.DISPLAY_NAME,
                FileColumns.DATE_MODIFIED,
                FileColumns.SIZE,
                FileColumns.MEDIA_TYPE
            )
            val sel = FileColumns.MEDIA_TYPE + " IN (?,?)"
            val args = arrayOf(
                FileColumns.MEDIA_TYPE_IMAGE.toString(),
                FileColumns.MEDIA_TYPE_VIDEO.toString()
            )
            ctx.contentResolver.query(
                MediaStore.Files.getContentUri("external"), proj, sel, args, null
            )?.use { c ->
                val iData = c.getColumnIndexOrThrow(FileColumns.DATA)
                val iName = c.getColumnIndexOrThrow(FileColumns.DISPLAY_NAME)
                val iDate = c.getColumnIndexOrThrow(FileColumns.DATE_MODIFIED)
                val iSize = c.getColumnIndexOrThrow(FileColumns.SIZE)
                val iType = c.getColumnIndexOrThrow(FileColumns.MEDIA_TYPE)
                while (c.moveToNext()) {
                    val path = c.getString(iData) ?: continue
                    if (path.contains("/Android/data/") || path.contains("/.")) continue
                    val f = File(path)
                    if (!f.exists()) continue
                    val name = c.getString(iName) ?: f.name
                    var date = c.getLong(iDate) * 1000L
                    if (date <= 0L) date = f.lastModified()
                    out.add(
                        MediaItem(
                            path, name, date, c.getLong(iSize),
                            c.getInt(iType) == FileColumns.MEDIA_TYPE_VIDEO
                        )
                    )
                }
            }
        } catch (e: Exception) {
            // sin resultados
        }
        return out
    }

    fun isHidden(dir: String, hidden: Set<String>): Boolean =
        hidden.any { dir == it || dir.startsWith("$it/") }

    // Saca las carpetas ocultas salvo que se hayan desbloqueado.
    fun visible(all: List<MediaItem>): List<MediaItem> {
        val app = App.inst
        if (app.unlocked) return all
        val h = app.hiddenFolders()
        if (h.isEmpty()) return all
        return all.filter { !isHidden(it.dir, h) }
    }

    fun folders(items: List<MediaItem>, hidden: Set<String>): List<FolderItem> =
        items.groupBy { it.dir }.map { (dir, list) ->
            val cover = list.maxByOrNull { it.dateMs }!!
            FolderItem(dir, File(dir).name, list.size, cover, isHidden(dir, hidden))
        }
}
