package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object OwnerProfileStorage {
    private const val PHOTO_FILE_NAME = "owner_profile_photo.jpg"
    private const val PREFS_NAME = "bmp_owner_ui_prefs"
    private const val KEY_PRIVACY_MASKED = "dashboard_privacy_masked"
    private const val MAX_PHOTO_DIMENSION = 512

    fun getPhotoFile(context: Context): File = File(context.applicationContext.filesDir, PHOTO_FILE_NAME)

    suspend fun saveOwnerPhotoFromUri(context: Context, uri: Uri): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val appContext = context.applicationContext
            val resolver = appContext.contentResolver

            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }

            var inSampleSize = 1
            val maxDim = maxOf(boundsOptions.outWidth, boundsOptions.outHeight)
            if (maxDim > MAX_PHOTO_DIMENSION) {
                var half = maxDim / 2
                while (half / inSampleSize >= MAX_PHOTO_DIMENSION) {
                    inSampleSize *= 2
                }
            }

            val decodeOptions = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return@withContext Result.failure(IllegalStateException("ছবিটি পড়া সম্ভব হয়নি।"))

            val targetFile = getPhotoFile(appContext)
            val tempFile = File(appContext.filesDir, "$PHOTO_FILE_NAME.tmp")
            FileOutputStream(tempFile).use { out ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 90, out)
                out.flush()
            }
            decoded.recycle()

            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun loadOwnerPhoto(context: Context): ImageBitmap? = withContext(Dispatchers.IO) {
        try {
            val file = getPhotoFile(context)
            if (!file.exists() || file.length() <= 0L) return@withContext null
            BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    suspend fun clearOwnerPhoto(context: Context): Boolean = withContext(Dispatchers.IO) {
        try {
            val file = getPhotoFile(context)
            if (file.exists()) file.delete() else true
        } catch (_: Exception) {
            false
        }
    }

    fun isPrivacyMasked(context: Context): Boolean {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_PRIVACY_MASKED, false)
    }

    fun setPrivacyMasked(context: Context, masked: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PRIVACY_MASKED, masked)
            .apply()
    }
}
