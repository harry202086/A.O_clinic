package com.aoclinic.system

import android.content.Context
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.os.Environment
import androidx.exifinterface.media.ExifInterface
import android.util.Log
import com.aoclinic.data.db.MediaDao
import com.aoclinic.data.db.MediaEntity
import com.aoclinic.data.db.VisitDao
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class MediaStoreManager(private val context: Context) {
    private val storage = FirebaseStorage.getInstance()

    fun visitMediaDir(visitId: String, clinicId: String = ""): File {
        val dir = File(clinicMediaRoot(clinicId), "visits/$visitId")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun clinicMediaRoot(clinicId: String = ""): File {
        val root = File(context.filesDir, "AO_Clinic_Data")
        val dir = if (clinicId.isNotBlank()) File(root, clinicId) else root
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun labMediaDir(clinicId: String = ""): File {
        val dir = File(clinicMediaRoot(clinicId), "lab")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun profileMediaDir(clinicId: String = ""): File {
        val dir = File(clinicMediaRoot(clinicId), "profiles")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    suspend fun saveProfileImage(uri: Uri, uid: String): String? {
        return try {
            val timestamp = System.currentTimeMillis()
            val fileName = "profile_${uid}_$timestamp.jpg"
            val dest = File(profileMediaDir(), fileName)
            
            context.contentResolver.openInputStream(uri).use { input ->
                if (input == null) return null
                val originalBitmap = BitmapFactory.decodeStream(input) ?: return null
                
                // Fix rotation and scale slightly
                val rotatedBitmap = fixRotation(uri, originalBitmap)
                
                // Cleanup old local files for this user
                profileMediaDir().listFiles { _, name -> name.startsWith("profile_$uid") }?.forEach { it.delete() }

                // Save locally with high quality
                saveBitmap(rotatedBitmap, dest, quality = 95, maxWidth = 1200)
                
                if (rotatedBitmap != originalBitmap) rotatedBitmap.recycle()
                originalBitmap.recycle()
            }

            // Upload to Cloud removed as requested - keeping it local only
            // val storageRef = storage.reference.child("profiles/$uid/avatar.jpg")
            // storageRef.putFile(Uri.fromFile(dest)).await()

            fileName
        } catch (e: Exception) {
            Log.e("MediaStoreManager", "Failed to save local profile image", e)
            null
        }
    }

    suspend fun downloadProfileImage(uid: String, targetFileName: String): String? {
        // Since we are not uploading, we cannot download. 
        // Returning null as the file won't exist in cloud.
        return null
    }

    fun getProfileFile(fileName: String): File = File(profileMediaDir(), fileName)

    fun saveImageToInternalStorage(uri: Uri): String? {
        return try {
            val fileName = "lab_${UUID.randomUUID()}.jpg"
            val dest = File(labMediaDir(), fileName)
            context.contentResolver.openInputStream(uri).use { input ->
                val originalBitmap = BitmapFactory.decodeStream(input) ?: return null
                saveBitmap(originalBitmap, dest, quality = 85, maxWidth = 1200)
                originalBitmap.recycle()
            }
            fileName
        } catch (e: Exception) {
            null
        }
    }

    fun getFile(name: String): File {
        val labFile = File(labMediaDir(), name)
        if (labFile.exists()) return labFile
        return File(clinicMediaRoot(), name)
    }

    /**
     * المبدأ الأساسي: حفظ الصورة محلياً مع ضغطها وإنتاج مصغرة (Thumbnail)
     */
    fun saveImageToVisit(visitId: String, sourceUri: Uri): String {
        val dir = visitMediaDir(visitId)
        val fileName = "img_${UUID.randomUUID()}.jpg"
        val dest = File(dir, fileName)
        val thumbDest = File(dir, "thumb_$fileName")

        try {
            context.contentResolver.openInputStream(sourceUri).use { input ->
                val originalBitmap = BitmapFactory.decodeStream(input) ?: return ""
                val rotatedBitmap = fixRotation(sourceUri, originalBitmap)

                // 2. حفظ النسخة الأصلية مضغوطة
                saveBitmap(rotatedBitmap, dest, quality = 80, maxWidth = 1600)

                // 3. حفظ المصغرة
                saveBitmap(rotatedBitmap, thumbDest, quality = 60, maxWidth = 300)
                
                if (rotatedBitmap != originalBitmap) rotatedBitmap.recycle()
                originalBitmap.recycle()
            }
        } catch (e: Exception) {
            return ""
        }
        return fileName
    }

    private fun fixRotation(uri: Uri, bitmap: Bitmap): Bitmap {
        return try {
            context.contentResolver.openInputStream(uri).use { input ->
                if (input == null) return bitmap
                val exif = ExifInterface(input)
                val orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                val matrix = Matrix()
                when (orientation) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                    ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                    ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                    else -> return bitmap
                }
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            }
        } catch (e: Exception) {
            bitmap
        }
    }

    fun saveBitmap(bitmap: Bitmap, file: File, quality: Int, maxWidth: Int) {
        var finalBitmap = bitmap
        if (bitmap.width > maxWidth) {
            val aspectRatio = bitmap.height.toDouble() / bitmap.width.toDouble()
            val targetHeight = (maxWidth * aspectRatio).toInt()
            finalBitmap = Bitmap.createScaledBitmap(bitmap, maxWidth, targetHeight, true)
        }

        FileOutputStream(file).use { out ->
            finalBitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        }
        
        if (finalBitmap != bitmap) finalBitmap.recycle()
    }

    suspend fun uploadToCloud(clinicId: String, visitId: String, fileName: String): Boolean {
        return try {
            val localFile = fileForVisit(visitId, fileName)
            if (!localFile.exists()) return false
            
            val storageRef = storage.reference.child("clinics/$clinicId/visits/$visitId/$fileName")
            storageRef.putFile(Uri.fromFile(localFile)).await()

            val thumbFile = fileForVisit(visitId, "thumb_$fileName")
            if (thumbFile.exists()) {
                val thumbRef = storage.reference.child("clinics/$clinicId/visits/$visitId/thumb_$fileName")
                thumbRef.putFile(Uri.fromFile(thumbFile)).await()
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    private val downloadJobs = ConcurrentHashMap<String, Deferred<File?>>()

    suspend fun downloadFromCloud(clinicId: String, visitId: String, fileName: String, isThumb: Boolean = false): File? {
        val targetName = if (isThumb) "thumb_$fileName" else fileName
        val localFile = fileForVisit(visitId, targetName)
        if (localFile.exists() && localFile.length() > 0L) return localFile

        val key = "$visitId/$targetName"
        val deferred = downloadJobs.computeIfAbsent(key) {
            CoroutineScope(Dispatchers.IO).async {
                val tempFile = File(localFile.parentFile, "$targetName.tmp_${UUID.randomUUID()}")
                try {
                    val storageRef = storage.reference.child("clinics/$clinicId/visits/$visitId/$targetName")
                    storageRef.getFile(tempFile).await()
                    if (tempFile.exists() && tempFile.length() > 0L) {
                        if (localFile.exists()) localFile.delete()
                        if (tempFile.renameTo(localFile)) {
                            localFile
                        } else {
                            tempFile.copyTo(localFile, overwrite = true)
                            tempFile.delete()
                            localFile
                        }
                    } else {
                        tempFile.delete()
                        null
                    }
                } catch (e: Exception) {
                    Log.e("MediaStoreManager", "Failed to download $targetName from cloud", e)
                    tempFile.delete()
                    null
                } finally {
                    downloadJobs.remove(key)
                }
            }
        }
        return deferred.await()
    }

    suspend fun deleteFromCloud(clinicId: String, visitId: String, fileName: String) {
        try {
            storage.reference.child("clinics/$clinicId/visits/$visitId/$fileName").delete().await()
            storage.reference.child("clinics/$clinicId/visits/$visitId/thumb_$fileName").delete().await()
        } catch (e: Exception) {
            Log.e("MediaStoreManager", "Failed to delete media from cloud", e)
        }
    }

    fun fileForVisit(visitId: String, fileName: String): File {
        val privateFile = File(visitMediaDir(visitId), fileName)
        if (privateFile.exists() && privateFile.length() > 0L) {
            return privateFile
        }
        if (com.aoclinic.BuildConfig.APPLICATION_ID == "com.aoclinic") {
            val legacyRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
            val legacyFile = File(legacyRoot, "AO_Clinic_Data/visits/$visitId/$fileName")
            if (legacyFile.exists() && legacyFile.length() > 0L) {
                try {
                    privateFile.parentFile?.mkdirs()
                    legacyFile.copyTo(privateFile, overwrite = true)
                    legacyFile.delete()
                    return privateFile
                } catch (e: Exception) {
                    return legacyFile
                }
            }
        }
        return privateFile
    }

    fun getAllLocalVisitIds(clinicId: String): Set<String> {
        val visitsDir = File(clinicMediaRoot(clinicId), "visits")
        if (!visitsDir.exists() || !visitsDir.isDirectory) return emptySet()
        return visitsDir.listFiles()?.filter { it.isDirectory }?.map { it.name }?.toSet() ?: emptySet()
    }

    fun createStagingDir(): File = File(context.cacheDir, "media_staging_${UUID.randomUUID()}").apply { mkdirs() }
    fun createRollbackDir(): File = File(context.cacheDir, "media_rollback_${UUID.randomUUID()}").apply { mkdirs() }

    fun stageMediaFile(stagingDir: File, path: String, bytes: ByteArray) {
        val parts = path.split("/")
        if (parts.size >= 3) {
            val visitId = parts[parts.size - 2]
            val fileName = parts[parts.size - 1]
            val visitDir = File(stagingDir, "visits/$visitId")
            if (!visitDir.exists()) visitDir.mkdirs()
            val destFile = File(visitDir, fileName)
            destFile.writeBytes(bytes)
        }
    }

    fun backupExistingMedia(visitIds: Set<String>, clinicId: String, rollbackDir: File) {
        visitIds.forEach { visitId ->
            val liveDir = visitMediaDir(visitId, clinicId)
            val backupVisitDir = File(rollbackDir, "visits/$visitId")
            backupVisitDir.mkdirs()
            if (liveDir.exists() && liveDir.isDirectory) {
                liveDir.listFiles()?.forEach { file ->
                    if (file.isFile) {
                        file.copyTo(File(backupVisitDir, file.name), overwrite = true)
                    }
                }
            }
        }
    }

    fun commitStagedMedia(stagingDir: File, clinicId: String, visitIds: Set<String>) {
        visitIds.forEach { visitId ->
            val liveDir = visitMediaDir(visitId, clinicId)
            if (!liveDir.exists()) liveDir.mkdirs()

            val stagedVisitDir = File(stagingDir, "visits/$visitId")
            val stagedFileNames = if (stagedVisitDir.exists() && stagedVisitDir.isDirectory) {
                stagedVisitDir.listFiles()?.filter { it.isFile }?.map { it.name }?.toSet() ?: emptySet()
            } else {
                emptySet()
            }

            // 1. Remove stale/orphan live files not present in staging
            liveDir.listFiles()?.forEach { liveFile ->
                if (liveFile.isFile && !stagedFileNames.contains(liveFile.name)) {
                    liveFile.delete()
                }
            }

            // 2. Copy staged files to live
            if (stagedVisitDir.exists() && stagedVisitDir.isDirectory) {
                stagedVisitDir.listFiles()?.forEach { stagedFile ->
                    if (stagedFile.isFile) {
                        stagedFile.copyTo(File(liveDir, stagedFile.name), overwrite = true)
                    }
                }
            }
        }
    }

    fun rollbackMedia(rollbackDir: File, clinicId: String, visitIds: Set<String>) {
        visitIds.forEach { visitId ->
            val liveDir = visitMediaDir(visitId, clinicId)
            if (liveDir.exists()) {
                liveDir.deleteRecursively()
            }
            liveDir.mkdirs()

            val backupVisitDir = File(rollbackDir, "visits/$visitId")
            if (backupVisitDir.exists() && backupVisitDir.isDirectory) {
                backupVisitDir.listFiles()?.forEach { file ->
                    if (file.isFile) {
                        file.copyTo(File(liveDir, file.name), overwrite = true)
                    }
                }
            }
        }
    }

    fun deleteDir(dir: File) {
        try {
            if (dir.exists()) dir.deleteRecursively()
        } catch (e: Exception) {
            Log.e("MediaStoreManager", "Failed to delete temp dir", e)
        }
    }

    suspend fun recoverOrphanedMedia(mediaDao: MediaDao, visitDao: VisitDao, clinicId: String) {
        try {
            val dbMediaList = mediaDao.getAllOnce(clinicId)
            val knownFileNames = dbMediaList.map { it.fileName }.toSet()
            val visitsDir = File(clinicMediaRoot(clinicId), "visits")
            if (visitsDir.exists() && visitsDir.isDirectory) {
                visitsDir.listFiles()?.forEach { vDir ->
                    if (vDir.isDirectory) {
                        val visitId = vDir.name
                        val visitObj = visitDao.getByIdOnce(visitId)
                        if (visitObj != null && !visitObj.isDeleted && visitObj.clinicId == clinicId) {
                            val patientId = visitObj.patientId
                            if (patientId.isNotBlank()) {
                                vDir.listFiles { _, name -> !name.startsWith("thumb_") && name.endsWith(".jpg") }?.forEach { f ->
                                    if (!knownFileNames.contains(f.name) && f.exists() && f.length() > 0L) {
                                        val recovered = MediaEntity(
                                            id = "RECOVERED_${Math.abs(f.name.hashCode())}",
                                            clinicId = clinicId,
                                            patientId = patientId,
                                            visitId = visitId,
                                            fileName = f.name,
                                            createdAt = f.lastModified()
                                        )
                                        mediaDao.upsert(recovered)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("MediaStoreManager", "Orphan recovery encountered non-fatal error", e)
        }
    }
}
