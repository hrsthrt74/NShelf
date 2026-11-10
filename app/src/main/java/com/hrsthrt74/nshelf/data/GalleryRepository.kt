package com.hrsthrt74.nshelf.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class GalleryItem(
    val uri: Uri,
    val displayName: String,
    val dateAdded: Long,
    val isVideo: Boolean,
)

/**
 * 读本 App 存进相册的媒体。
 *
 * Android 10 起，没有存储权限的 App 查询 MediaStore 只会拿到自己写入的条目，
 * 所以这里既不需要权限，也不会混进别的 App 的图片。
 */
class GalleryRepository(private val context: Context) {

    suspend fun load(): List<GalleryItem> = withContext(Dispatchers.IO) {
        val images = query(
            collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            relativePath = "${Environment.DIRECTORY_PICTURES}/${MediaStoreSink.FOLDER}",
            isVideo = false,
        )
        val videos = query(
            collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            relativePath = "${Environment.DIRECTORY_MOVIES}/${MediaStoreSink.FOLDER}",
            isVideo = true,
        )
        (images + videos).sortedByDescending { it.dateAdded }
    }

    private fun query(collection: Uri, relativePath: String, isVideo: Boolean): List<GalleryItem> {
        val resolver: ContentResolver = context.contentResolver
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_ADDED,
        )
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        val args = arrayOf("$relativePath/%")
        val items = mutableListOf<GalleryItem>()
        runCatching {
            resolver.query(collection, projection, selection, args, "${MediaStore.MediaColumns.DATE_ADDED} DESC")
                ?.use { cursor ->
                    val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                    val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                    val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idColumn)
                        items += GalleryItem(
                            uri = Uri.withAppendedPath(collection, id.toString()),
                            displayName = cursor.getString(nameColumn).orEmpty(),
                            dateAdded = cursor.getLong(dateColumn),
                            isVideo = isVideo,
                        )
                    }
                }
        }
        return items
    }
}
