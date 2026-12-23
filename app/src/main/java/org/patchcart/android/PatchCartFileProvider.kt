package org.patchcart.android

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

/**
 * Zero-dependency read-only ContentProvider for sharing PatchCart `.wav` recordings and `.patchcart.json`
 * patches via Android's Share Sheet (`Intent.ACTION_SEND`) without pulling AndroidX.
 *
 * Supported URI paths:
 * - `content://org.patchcart.fileprovider/wav/<filename>.wav`
 * - `content://org.patchcart.fileprovider/share/<filename>.patchcart.json`
 */
class PatchCartFileProvider : ContentProvider() {

    companion object {

        fun uriForWav(context: Context, fileName: String): Uri =
            Uri.Builder().scheme("content").authority(context.packageName + ".fileprovider").appendPath("wav").appendPath(fileName).build()

        fun uriForSharedPatch(context: Context, fileName: String): Uri =
            Uri.Builder().scheme("content").authority(context.packageName + ".fileprovider").appendPath("share").appendPath(fileName).build()

        fun recDir(context: Context): File =
            File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir, "PatchCart").apply { mkdirs() }

        fun shareCacheDir(context: Context): File =
            File(context.cacheDir, "share").apply { mkdirs() }
    }

    override fun onCreate(): Boolean = true

    private fun resolveFile(uri: Uri): File? {
        val ctx = context ?: return null
        val segs = uri.pathSegments
        if (segs.size != 2) return null
        val bucket = segs[0]
        val name = segs[1]
        if (name.contains('/') || name.contains('\\') || name.contains("..")) return null
        val base = when (bucket) {
            "wav" -> recDir(ctx)
            "share" -> shareCacheDir(ctx)
            else -> return null
        }
        val target = File(base, name).canonicalFile
        val baseCanon = base.canonicalFile
        if (!target.path.startsWith(baseCanon.path + File.separator)) return null
        return target
    }

    override fun getType(uri: Uri): String {
        val name = uri.lastPathSegment?.lowercase() ?: return "application/octet-stream"
        return when {
            name.endsWith(".wav") -> "audio/wav"
            name.endsWith(".json") -> "application/json"
            else -> "application/octet-stream"
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val f = resolveFile(uri) ?: throw FileNotFoundException("Invalid URI: $uri")
        if (!f.exists() || !f.isFile) throw FileNotFoundException("Missing file: ${f.name}")
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        val f = resolveFile(uri) ?: return null
        if (!f.exists()) return null
        val cols = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val cursor = MatrixCursor(cols, 1)
        val row = Array<Any?>(cols.size) { i ->
            when (cols[i]) {
                OpenableColumns.DISPLAY_NAME -> f.name
                OpenableColumns.SIZE -> f.length()
                else -> null
            }
        }
        cursor.addRow(row)
        return cursor
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
