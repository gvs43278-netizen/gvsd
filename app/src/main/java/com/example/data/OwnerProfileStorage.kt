package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

object OwnerProfileStorage {
    private const val PHOTO_FILE_NAME = "owner_profile_photo.jpg"
    private const val EMP_PHOTO_DIR = "employee_photos"
    private const val PARTNER_PHOTO_DIR = "partner_photos"
    private const val PREFS_NAME = "bmp_owner_ui_prefs"
    private const val KEY_PRIVACY_MASKED = "dashboard_privacy_masked"
    private const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
    private const val KEY_BIOMETRIC_ENABLED = "app_lock_biometric_enabled"
    private const val KEY_PIN_HASH = "app_lock_pin_hash"
    private const val KEY_PIN_SALT = "app_lock_pin_salt"
    private const val MAX_PHOTO_DIMENSION = 512

    private val _partnerPhotoVersion = MutableStateFlow(0)
    val partnerPhotoVersion: StateFlow<Int> = _partnerPhotoVersion.asStateFlow()

    fun getPhotoFile(context: Context): File = File(context.applicationContext.filesDir, PHOTO_FILE_NAME)

    fun getEmployeePhotoFile(context: Context, email: String): File {
        val dir = File(context.applicationContext.filesDir, EMP_PHOTO_DIR).apply { mkdirs() }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(email.trim().lowercase(Locale.ENGLISH).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(24)
        return File(dir, "emp_$digest.jpg")
    }

    suspend fun saveOwnerPhotoFromUri(context: Context, uri: Uri): Result<Boolean> {
        return saveResizedPhotoFromUri(context, uri, getPhotoFile(context))
    }

    suspend fun loadOwnerPhoto(context: Context): ImageBitmap? {
        return loadPhotoFromFile(getPhotoFile(context))
    }

    suspend fun clearOwnerPhoto(context: Context): Boolean = withContext(Dispatchers.IO) {
        try {
            val file = getPhotoFile(context)
            if (file.exists()) file.delete() else true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun saveEmployeePhotoFromUri(context: Context, email: String, uri: Uri): Result<Boolean> {
        return saveResizedPhotoFromUri(context, uri, getEmployeePhotoFile(context, email))
    }

    suspend fun loadEmployeePhoto(context: Context, email: String): ImageBitmap? {
        if (email.isBlank()) return null
        return loadPhotoFromFile(getEmployeePhotoFile(context, email))
    }

    suspend fun clearEmployeePhoto(context: Context, email: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val file = getEmployeePhotoFile(context, email)
            if (file.exists()) file.delete() else true
        } catch (_: Exception) {
            false
        }
    }

    fun getPartnerPhotoFile(context: Context, partnerId: String): File {
        val dir = File(context.applicationContext.filesDir, PARTNER_PHOTO_DIR).apply { mkdirs() }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(partnerId.trim().lowercase(Locale.ENGLISH).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(24)
        return File(dir, "partner_$digest.jpg")
    }

    suspend fun savePartnerPhotoFromUri(context: Context, partnerId: String, uri: Uri): Result<Boolean> {
        if (partnerId.isBlank()) return Result.failure(IllegalArgumentException("অবৈধ পার্টনার আইডি।"))
        val res = saveResizedPhotoFromUri(context, uri, getPartnerPhotoFile(context, partnerId))
        if (res.isSuccess) {
            _partnerPhotoVersion.value += 1
        }
        return res
    }

    suspend fun loadPartnerPhoto(context: Context, partnerId: String): ImageBitmap? {
        if (partnerId.isBlank()) return null
        return loadPhotoFromFile(getPartnerPhotoFile(context, partnerId))
    }

    suspend fun clearPartnerPhoto(context: Context, partnerId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            if (partnerId.isBlank()) return@withContext false
            val file = getPartnerPhotoFile(context, partnerId)
            val deleted = if (file.exists()) file.delete() else true
            if (deleted) {
                _partnerPhotoVersion.value += 1
            }
            deleted
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun saveResizedPhotoFromUri(
        context: Context,
        uri: Uri,
        targetFile: File
    ): Result<Boolean> = withContext(Dispatchers.IO) {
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

            targetFile.parentFile?.mkdirs()
            val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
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

    private suspend fun loadPhotoFromFile(file: File): ImageBitmap? = withContext(Dispatchers.IO) {
        try {
            if (!file.exists() || file.length() <= 0L) return@withContext null
            BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
        } catch (_: Exception) {
            null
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

    // --- APP LOCK (PIN & BIOMETRIC PREFERENCES) ---

    fun isAppLockEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_APP_LOCK_ENABLED, false) && hasAppPin(context)
    }

    fun hasAppPin(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank()
    }

    fun isBiometricLockEnabled(context: Context): Boolean {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_BIOMETRIC_ENABLED, true)
    }

    fun setBiometricLockEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_BIOMETRIC_ENABLED, enabled)
            .apply()
    }

    fun setAppLockEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_APP_LOCK_ENABLED, enabled)
            .apply()
    }

    fun setAppPinAndEnable(context: Context, rawPin: String, biometricEnabled: Boolean) {
        val pin = rawPin.trim()
        require(pin.length in 4..6 && pin.all { it.isDigit() }) {
            "৪ থেকে ৬ সংখ্যার PIN দিন।"
        }
        val saltBytes = ByteArray(16)
        SecureRandom().nextBytes(saltBytes)
        val salt = saltBytes.joinToString("") { "%02x".format(it) }
        val hash = sha256("$salt:$pin")
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PIN_SALT, salt)
            .putString(KEY_PIN_HASH, hash)
            .putBoolean(KEY_APP_LOCK_ENABLED, true)
            .putBoolean(KEY_BIOMETRIC_ENABLED, biometricEnabled)
            .apply()
    }

    fun verifyAppPin(context: Context, rawPin: String): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val salt = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val expectedHash = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val actualHash = sha256("$salt:${rawPin.trim()}")
        return MessageDigest.isEqual(expectedHash.toByteArray(Charsets.UTF_8), actualHash.toByteArray(Charsets.UTF_8))
    }

    fun clearAppLock(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_PIN_SALT)
            .remove(KEY_PIN_HASH)
            .putBoolean(KEY_APP_LOCK_ENABLED, false)
            .apply()
    }

    private fun sha256(input: String): String {
        return MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
}

object AppLockGuard {
    @Volatile
    private var suppressNextBackgroundLock: Boolean = false

    fun suppressNextLock() {
        suppressNextBackgroundLock = true
    }

    fun consumeSuppressFlag(): Boolean {
        val current = suppressNextBackgroundLock
        suppressNextBackgroundLock = false
        return current
    }
}
