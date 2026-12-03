package com.aoclinic.system

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class DriveFileInfo(
    val id: String,
    val name: String,
    val modifiedTime: String,
    val size: Long
)

sealed class DriveResult<out T> {
    data class Success<out T>(val data: T) : DriveResult<T>()
    data class Error(val code: Int, val message: String) : DriveResult<Nothing>()
}

@Singleton
class DriveAppDataStore @Inject constructor(
    private val apiBase: String = "https://www.googleapis.com",
    private val uploadBase: String = "https://www.googleapis.com/upload"
) {
    private val connectTimeoutMs = 30_000
    private val readTimeoutMs = 120_000

    suspend fun findFile(accessToken: String, name: String): DriveResult<DriveFileInfo?> =
        withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val escapedName = name.replace("'", "\\'")
                val query = "name = '$escapedName' and trashed = false"
                val encodedQuery = URLEncoder.encode(query, "UTF-8")
                val urlString = "$apiBase/drive/v3/files?spaces=appDataFolder&q=$encodedQuery&fields=files(id,name,modifiedTime,size)"

                val url = URL(urlString)
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = connectTimeoutMs
                    readTimeout = readTimeoutMs
                    setRequestProperty("Authorization", "Bearer $accessToken")
                }

                val responseCode = connection.responseCode
                if (responseCode in 200..299) {
                    val responseBody = connection.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(responseBody)
                    val filesArray = json.optJSONArray("files")
                    if (filesArray != null && filesArray.length() > 0) {
                        val firstObj = filesArray.getJSONObject(0)
                        val fileInfo = DriveFileInfo(
                            id = firstObj.optString("id", ""),
                            name = firstObj.optString("name", ""),
                            modifiedTime = firstObj.optString("modifiedTime", ""),
                            size = firstObj.optLong("size", 0L)
                        )
                        DriveResult.Success(fileInfo)
                    } else {
                        DriveResult.Success(null)
                    }
                } else {
                    val errorMsg = extractErrorMessage(connection, responseCode)
                    DriveResult.Error(responseCode, errorMsg)
                }
            } catch (e: Exception) {
                DriveResult.Error(0, e.message ?: "Network error during findFile")
            } finally {
                connection?.disconnect()
            }
        }

    suspend fun uploadOrUpdate(
        accessToken: String,
        name: String,
        file: File
    ): DriveResult<DriveFileInfo> = withContext(Dispatchers.IO) {
        if (!file.exists()) {
            return@withContext DriveResult.Error(400, "Source file does not exist: ${file.name}")
        }

        when (val findResult = findFile(accessToken, name)) {
            is DriveResult.Error -> findResult
            is DriveResult.Success -> {
                val existingFile = findResult.data
                val fileId = if (existingFile != null) {
                    existingFile.id
                } else {
                    when (val createResult = createFileMetadata(accessToken, name)) {
                        is DriveResult.Error -> return@withContext createResult
                        is DriveResult.Success -> createResult.data
                    }
                }

                uploadFileContent(accessToken, fileId, name, file)
            }
        }
    }

    private fun createFileMetadata(accessToken: String, name: String): DriveResult<String> {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL("$apiBase/drive/v3/files")
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                doOutput = true
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }

            val bodyJson = JSONObject().apply {
                put("name", name)
                put("parents", org.json.JSONArray().apply { put("appDataFolder") })
            }.toString()

            val bodyBytes = bodyJson.toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(bodyBytes.size)
            connection.outputStream.use { it.write(bodyBytes) }

            val responseCode = connection.responseCode
            if (responseCode in 200..299) {
                val responseBody = connection.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(responseBody)
                val id = json.optString("id", "")
                if (id.isNotBlank()) {
                    DriveResult.Success(id)
                } else {
                    DriveResult.Error(responseCode, "Missing file ID in creation response")
                }
            } else {
                val errorMsg = extractErrorMessage(connection, responseCode)
                DriveResult.Error(responseCode, errorMsg)
            }
        } catch (e: Exception) {
            DriveResult.Error(0, e.message ?: "Network error during metadata creation")
        } finally {
            connection?.disconnect()
        }
    }

    private fun uploadFileContent(
        accessToken: String,
        fileId: String,
        name: String,
        file: File
    ): DriveResult<DriveFileInfo> {
        var connection: HttpURLConnection? = null
        return try {
            val urlString = "$uploadBase/drive/v3/files/$fileId?uploadType=media&fields=id,name,modifiedTime,size"
            val url = URL(urlString)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("X-HTTP-Method-Override", "PATCH")
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                doOutput = true
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", "application/octet-stream")
                setFixedLengthStreamingMode(file.length())
            }

            FileInputStream(file).use { input ->
                connection.outputStream.use { output ->
                    val buffer = ByteArray(8192)
                    var bytesRead: Int
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                    }
                    output.flush()
                }
            }

            val responseCode = connection.responseCode
            if (responseCode in 200..299) {
                val responseBody = connection.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(responseBody)
                val info = DriveFileInfo(
                    id = json.optString("id", fileId),
                    name = json.optString("name", name),
                    modifiedTime = json.optString("modifiedTime", ""),
                    size = json.optLong("size", file.length())
                )
                DriveResult.Success(info)
            } else {
                val errorMsg = extractErrorMessage(connection, responseCode)
                DriveResult.Error(responseCode, errorMsg)
            }
        } catch (e: Exception) {
            DriveResult.Error(0, e.message ?: "Network error during content upload")
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun download(
        accessToken: String,
        name: String,
        target: File
    ): DriveResult<File> = withContext(Dispatchers.IO) {
        when (val findResult = findFile(accessToken, name)) {
            is DriveResult.Error -> findResult
            is DriveResult.Success -> {
                val existingFile = findResult.data
                    ?: return@withContext DriveResult.Error(404, "File not found: $name")

                downloadContent(accessToken, existingFile.id, target)
            }
        }
    }

    private fun downloadContent(accessToken: String, fileId: String, target: File): DriveResult<File> {
        var connection: HttpURLConnection? = null
        val parentDir = target.parentFile ?: File(".")
        if (!parentDir.exists()) parentDir.mkdirs()
        val tempFile = File(parentDir, "${target.name}.tmp_${UUID.randomUUID()}")

        return try {
            val urlString = "$apiBase/drive/v3/files/$fileId?alt=media"
            val url = URL(urlString)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                setRequestProperty("Authorization", "Bearer $accessToken")
            }

            val responseCode = connection.responseCode
            if (responseCode in 200..299) {
                connection.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(8192)
                        var bytesRead: Int
                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            output.write(buffer, 0, bytesRead)
                        }
                        output.flush()
                    }
                }

                if (target.exists()) target.delete()
                if (tempFile.renameTo(target)) {
                    DriveResult.Success(target)
                } else {
                    tempFile.copyTo(target, overwrite = true)
                    tempFile.delete()
                    DriveResult.Success(target)
                }
            } else {
                if (tempFile.exists()) tempFile.delete()
                val errorMsg = extractErrorMessage(connection, responseCode)
                DriveResult.Error(responseCode, errorMsg)
            }
        } catch (e: Exception) {
            if (tempFile.exists()) tempFile.delete()
            DriveResult.Error(0, e.message ?: "Network error during download")
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun getLastModified(accessToken: String, name: String): DriveResult<String?> =
        withContext(Dispatchers.IO) {
            when (val result = findFile(accessToken, name)) {
                is DriveResult.Error -> result
                is DriveResult.Success -> DriveResult.Success(result.data?.modifiedTime)
            }
        }

    private fun extractErrorMessage(connection: HttpURLConnection, responseCode: Int): String {
        return try {
            val errorStream = connection.errorStream ?: connection.inputStream
            val text = errorStream?.bufferedReader()?.use { it.readText() } ?: ""
            if (text.isNotBlank()) {
                val json = JSONObject(text)
                val errObj = json.optJSONObject("error")
                if (errObj != null) {
                    val msg = errObj.optString("message", "")
                    if (msg.isNotBlank()) return msg
                }
            }
            "HTTP error $responseCode"
        } catch (_: Exception) {
            "HTTP error $responseCode"
        }
    }
}
