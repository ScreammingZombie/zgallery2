package com.pvm.zombiegallery

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File

object FileOps {

    fun mimeOf(path: String): String {
        val ext = File(path).extension.lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
    }

    fun isVideo(path: String): Boolean = mimeOf(path).startsWith("video/")

    // Avisa al sistema que los archivos cambiaron (o ya no existen).
    fun scan(ctx: Context, vararg paths: String) {
        try {
            MediaScannerConnection.scanFile(ctx.applicationContext, paths, null, null)
        } catch (e: Exception) {
            // nada
        }
    }

    fun delete(ctx: Context, paths: List<String>): Int {
        var n = 0
        for (p in paths) {
            if (File(p).delete()) n++
        }
        scan(ctx, *paths.toTypedArray())
        return n
    }

    // Devuelve la ruta nueva, o null si no se pudo (por ejemplo, ya existe ese nombre).
    fun rename(ctx: Context, path: String, newBase: String): String? {
        val f = File(path)
        val ext = f.extension
        val name = if (ext.isEmpty()) newBase else "$newBase.$ext"
        val dst = File(f.parentFile, name)
        if (dst.exists()) return null
        if (!f.renameTo(dst)) return null
        scan(ctx, path, dst.path)
        return dst.path
    }

    fun uniqueFile(dir: File, name: String): File {
        var f = File(dir, name)
        if (!f.exists()) return f
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (true) {
            f = File(dir, "$base ($i)$ext")
            if (!f.exists()) return f
            i++
        }
    }

    private fun copyFile(src: File, dst: File): Boolean = try {
        src.inputStream().use { i -> dst.outputStream().use { o -> i.copyTo(o) } }
        dst.setLastModified(src.lastModified())
        true
    } catch (e: Exception) {
        dst.delete()
        false
    }

    // Mueve o copia varios archivos a una carpeta. Devuelve cuantos se pudieron.
    fun transfer(ctx: Context, paths: List<String>, dir: File, move: Boolean): Int {
        if (!dir.exists() && !dir.mkdirs()) return 0
        var n = 0
        val touched = ArrayList<String>()
        for (p in paths) {
            val src = File(p)
            if (!src.exists()) continue
            if (move && src.parentFile?.absolutePath == dir.absolutePath) continue
            val dst = uniqueFile(dir, src.name)
            val ok = if (move) {
                if (src.renameTo(dst)) true else copyFile(src, dst) && src.delete()
            } else {
                copyFile(src, dst)
            }
            if (ok) {
                n++
                touched.add(dst.path)
                if (move) touched.add(p)
            }
        }
        if (touched.isNotEmpty()) scan(ctx, *touched.toTypedArray())
        return n
    }

    // ---- Carpetas enteras ----

    fun isInside(child: File, parent: File): Boolean {
        val c = child.canonicalPath
        val p = parent.canonicalPath
        return c == p || c.startsWith(p + File.separator)
    }

    // Borra las fotos y videos de la carpeta; si queda vacia, borra tambien la carpeta.
    fun deleteFolder(ctx: Context, dir: File, mediaPaths: List<String>): Int {
        var n = 0
        for (p in mediaPaths) {
            if (File(p).delete()) n++
        }
        if (mediaPaths.isNotEmpty()) scan(ctx, *mediaPaths.toTypedArray())
        val left = dir.list()
        if (left != null && left.isEmpty()) dir.delete()
        return n
    }

    private fun copyDir(src: File, dst: File): Boolean {
        if (!dst.exists() && !dst.mkdirs()) return false
        val kids = src.listFiles() ?: return false
        var ok = true
        for (k in kids) {
            val t = File(dst, k.name)
            if (k.isDirectory) {
                if (!copyDir(k, t)) ok = false
            } else if (!copyFile(k, t)) {
                ok = false
            }
        }
        dst.setLastModified(src.lastModified())
        return ok
    }

    // Mueve o copia una carpeta entera (con todo lo que tiene adentro) dentro de otra.
    // Devuelve la ruta nueva, o null si no se pudo.
    fun transferFolder(ctx: Context, src: File, destParent: File, move: Boolean): String? {
        if (!src.isDirectory) return null
        if (!destParent.exists() && !destParent.mkdirs()) return null
        if (isInside(destParent, src)) return null // no se puede meter una carpeta dentro de si misma
        if (move && src.parentFile?.canonicalPath == destParent.canonicalPath) return null
        val dst = uniqueFile(destParent, src.name)
        val oldFiles = src.walkTopDown().filter { it.isFile }.map { it.path }.toList()
        val srcPath = src.path
        if (move) {
            if (!src.renameTo(dst)) {
                if (!copyDir(src, dst)) {
                    dst.deleteRecursively()
                    return null
                }
                src.deleteRecursively()
            }
        } else if (!copyDir(src, dst)) {
            dst.deleteRecursively()
            return null
        }
        val toScan = ArrayList<String>()
        for (o in oldFiles) toScan.add(dst.path + o.removePrefix(srcPath))
        if (move) toScan.addAll(oldFiles)
        if (toScan.isNotEmpty()) scan(ctx, *toScan.toTypedArray())
        return dst.path
    }

    fun share(ctx: Context, paths: List<String>) {
        val uris = ArrayList<Uri>()
        for (p in paths) {
            uris.add(FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", File(p)))
        }
        if (uris.isEmpty()) return
        val intent: Intent
        if (uris.size == 1) {
            intent = Intent(Intent.ACTION_SEND)
            intent.putExtra(Intent.EXTRA_STREAM, uris[0])
            intent.type = mimeOf(paths[0])
        } else {
            intent = Intent(Intent.ACTION_SEND_MULTIPLE)
            intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            val allVideo = paths.all { isVideo(it) }
            val allImage = paths.none { isVideo(it) }
            intent.type = if (allVideo) "video/*" else if (allImage) "image/*" else "*/*"
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(intent, "Compartir"))
    }

    // Guarda el bitmap editado. Devuelve la ruta del archivo guardado o null si fallo.
    fun saveBitmap(ctx: Context, bmp: Bitmap, origPath: String, asCopy: Boolean): String? {
        val orig = File(origPath)
        val dir = orig.parentFile ?: return null
        val ext = orig.extension.lowercase()
        val base = orig.nameWithoutExtension
        val fmt: Bitmap.CompressFormat
        val outExt: String
        when (ext) {
            "jpg", "jpeg" -> {
                fmt = Bitmap.CompressFormat.JPEG
                outExt = ext
            }
            "png" -> {
                fmt = Bitmap.CompressFormat.PNG
                outExt = "png"
            }
            "webp" -> {
                fmt = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSLESS
                else Bitmap.CompressFormat.WEBP
                outExt = "webp"
            }
            else -> {
                fmt = Bitmap.CompressFormat.JPEG
                outExt = "jpg"
            }
        }
        val dst: File = when {
            asCopy -> uniqueFile(dir, "${base}_editada.$outExt")
            outExt == ext -> orig
            else -> uniqueFile(dir, "$base.$outExt")
        }
        val tmp = File(dir, ".zg_tmp_${System.nanoTime()}")
        val ok = try {
            tmp.outputStream().use { bmp.compress(fmt, 95, it) }
        } catch (e: Exception) {
            false
        }
        if (!ok) {
            tmp.delete()
            return null
        }
        if (dst.exists()) dst.delete()
        if (!tmp.renameTo(dst)) {
            tmp.delete()
            return null
        }
        if (!asCopy && dst.path != orig.path) orig.delete()
        scan(ctx, orig.path, dst.path)
        return dst.path
    }
}
