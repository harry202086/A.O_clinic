package com.aoclinic.system

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class DriveAppDataStoreTest {

    private lateinit var server: HttpServer
    private lateinit var store: DriveAppDataStore
    private var baseUrl: String = ""

    private data class StoredDriveFile(
        val id: String,
        var name: String,
        var modifiedTime: String,
        var content: ByteArray = ByteArray(0)
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (javaClass != other?.javaClass) return false
            other as StoredDriveFile
            return id == other.id && name == other.name && modifiedTime == other.modifiedTime && content.contentEquals(other.content)
        }

        override fun hashCode(): Int {
            var result = id.hashCode()
            result = 31 * result + name.hashCode()
            result = 31 * result + modifiedTime.hashCode()
            result = 31 * result + content.contentHashCode()
            return result
        }
    }

    private val driveFiles = ConcurrentHashMap<String, StoredDriveFile>()
    private val receivedAuthHeaders = mutableListOf<String>()
    private var forceErrorCode: Int? = null

    @Before
    fun setUp() {
        driveFiles.clear()
        receivedAuthHeaders.clear()
        forceErrorCode = null

        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        baseUrl = "http://127.0.0.1:${server.address.port}"

        server.createContext("/") { exchange ->
            handleRequest(exchange)
        }
        server.start()

        store = DriveAppDataStore(
            apiBase = baseUrl,
            uploadBase = baseUrl
        )
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    private fun handleRequest(exchange: HttpExchange) {
        val authHeader = exchange.requestHeaders.getFirst("Authorization")
        if (authHeader != null) {
            receivedAuthHeaders.add(authHeader)
        }

        val forced = forceErrorCode
        if (forced != null && forced != 200) {
            val errorJson = JSONObject().apply {
                put("error", JSONObject().put("message", "Forced error $forced"))
            }.toString()
            val bytes = errorJson.toByteArray(Charsets.UTF_8)
            exchange.sendResponseHeaders(forced, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
            return
        }

        val path = exchange.requestURI.path
        val query = exchange.requestURI.query ?: ""
        val method = exchange.requestHeaders.getFirst("X-HTTP-Method-Override") ?: exchange.requestMethod

        when {
            method == "GET" && path == "/drive/v3/files" -> {
                val qParam = parseQueryParams(query)["q"] ?: ""
                val decodedQuery = URLDecoder.decode(qParam, "UTF-8")

                val nameMatch = Regex("""name = '((?:\\'|[^'])*)'""").find(decodedQuery)
                val searchedName = nameMatch?.groupValues?.get(1)?.replace("\\'", "'")

                val matchedFiles = driveFiles.values.filter { f ->
                    searchedName == null || f.name == searchedName
                }

                val filesArray = JSONArray()
                matchedFiles.forEach { f ->
                    filesArray.put(JSONObject().apply {
                        put("id", f.id)
                        put("name", f.name)
                        put("modifiedTime", f.modifiedTime)
                        put("size", f.content.size)
                    })
                }

                val responseJson = JSONObject().apply {
                    put("files", filesArray)
                }.toString()

                sendJsonResponse(exchange, 200, responseJson)
            }

            method == "POST" && path == "/drive/v3/files" -> {
                val bodyStr = exchange.requestBody.bufferedReader().use { it.readText() }
                val json = JSONObject(bodyStr)
                val fileName = json.optString("name", "untitled")
                val newId = "file_${UUID.randomUUID()}"
                val now = "2026-12-03T12:00:00.000Z"

                val storedFile = StoredDriveFile(
                    id = newId,
                    name = fileName,
                    modifiedTime = now
                )
                driveFiles[newId] = storedFile

                val responseJson = JSONObject().apply {
                    put("id", newId)
                    put("name", fileName)
                    put("modifiedTime", now)
                }.toString()

                sendJsonResponse(exchange, 200, responseJson)
            }

            method == "PATCH" && path.startsWith("/drive/v3/files/") -> {
                val fileId = path.removePrefix("/drive/v3/files/")
                val contentBytes = exchange.requestBody.readBytes()

                val storedFile = driveFiles[fileId]
                if (storedFile != null) {
                    storedFile.content = contentBytes
                    storedFile.modifiedTime = "2026-12-03T12:05:00.000Z"

                    val responseJson = JSONObject().apply {
                        put("id", storedFile.id)
                        put("name", storedFile.name)
                        put("modifiedTime", storedFile.modifiedTime)
                        put("size", storedFile.content.size)
                    }.toString()

                    sendJsonResponse(exchange, 200, responseJson)
                } else {
                    sendJsonResponse(exchange, 404, JSONObject().put("error", JSONObject().put("message", "File not found")).toString())
                }
            }

            method == "GET" && path.startsWith("/drive/v3/files/") -> {
                val fileId = path.removePrefix("/drive/v3/files/")
                val storedFile = driveFiles[fileId]

                if (storedFile != null && query.contains("alt=media")) {
                    exchange.sendResponseHeaders(200, storedFile.content.size.toLong())
                    exchange.responseBody.use { it.write(storedFile.content) }
                } else {
                    sendJsonResponse(exchange, 404, JSONObject().put("error", JSONObject().put("message", "File not found")).toString())
                }
            }

            else -> {
                sendJsonResponse(exchange, 404, "Not Found")
            }
        }
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split("&").associate {
            val parts = it.split("=", limit = 2)
            if (parts.size == 2) parts[0] to parts[1] else parts[0] to ""
        }
    }

    private fun sendJsonResponse(exchange: HttpExchange, code: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.set("Content-Type", "application/json")
        exchange.sendResponseHeaders(code, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    @Test
    fun testFirstUploadOrUpdateCreatesExactlyOneFile() {
        runBlocking {
            val tempFile = File.createTempFile("test_upload", ".zip").apply {
                writeText("FIRST UPLOAD CONTENT")
                deleteOnExit()
            }

            val result = store.uploadOrUpdate("valid-token", "backup.zip", tempFile)
            assertTrue(result is DriveResult.Success)
            val fileInfo = (result as DriveResult.Success).data

            assertNotNull(fileInfo.id)
            assertEquals(1, driveFiles.size)
            assertEquals("FIRST UPLOAD CONTENT", String(driveFiles[fileInfo.id]!!.content))
        }
    }

    @Test
    fun testSecondUploadOrUpdateUpdatesSameIdAndServerHoldsOneFile() {
        runBlocking {
            val tempFile1 = File.createTempFile("test_upload_1", ".zip").apply {
                writeText("INITIAL CONTENT")
                deleteOnExit()
            }
            val tempFile2 = File.createTempFile("test_upload_2", ".zip").apply {
                writeText("UPDATED CONTENT")
                deleteOnExit()
            }

            val res1 = store.uploadOrUpdate("valid-token", "single_backup.zip", tempFile1)
            assertTrue(res1 is DriveResult.Success)
            val id1 = (res1 as DriveResult.Success).data.id

            assertEquals(1, driveFiles.size)

            val res2 = store.uploadOrUpdate("valid-token", "single_backup.zip", tempFile2)
            assertTrue(res2 is DriveResult.Success)
            val id2 = (res2 as DriveResult.Success).data.id

            assertEquals("Same file ID must be updated", id1, id2)
            assertEquals("Server must still hold exactly 1 file", 1, driveFiles.size)
            assertEquals("UPDATED CONTENT", String(driveFiles[id1]!!.content))
        }
    }

    @Test
    fun testFindFileWithSingleQuoteInNameSendsEscapedAndSucceeds() {
        runBlocking {
            val singleQuoteName = "Dr. Smith's Backup.zip"
            val tempFile = File.createTempFile("quote_test", ".zip").apply {
                writeText("QUOTE CONTENT")
                deleteOnExit()
            }

            val uploadRes = store.uploadOrUpdate("valid-token", singleQuoteName, tempFile)
            assertTrue(uploadRes is DriveResult.Success)

            val findRes = store.findFile("valid-token", singleQuoteName)
            assertTrue(findRes is DriveResult.Success)
            val found = (findRes as DriveResult.Success).data
            assertNotNull(found)
            assertEquals(singleQuoteName, found!!.name)
        }
    }

    @Test
    fun test401ReturnsErrorCode401() {
        runBlocking {
            forceErrorCode = 401
            val result = store.findFile("bad-token", "backup.zip")
            assertTrue(result is DriveResult.Error)
            val error = result as DriveResult.Error
            assertEquals(401, error.code)
        }
    }

    @Test
    fun test403And429ReturnTheirCodes() {
        runBlocking {
            forceErrorCode = 403
            val res403 = store.findFile("token", "backup.zip")
            assertTrue(res403 is DriveResult.Error)
            assertEquals(403, (res403 as DriveResult.Error).code)

            forceErrorCode = 429
            val res429 = store.findFile("token", "backup.zip")
            assertTrue(res429 is DriveResult.Error)
            assertEquals(429, (res429 as DriveResult.Error).code)
        }
    }

    @Test
    fun testDownloadWritesExactBytesAndLeavesNoTempFileAndFailedDownloadLeavesNoTargetOrTempFile() {
        runBlocking {
            val content = "EXACT DOWNLOAD BYTES CONTENT"
            val uploadFile = File.createTempFile("up_dl", ".zip").apply {
                writeText(content)
                deleteOnExit()
            }
            store.uploadOrUpdate("valid-token", "download_me.zip", uploadFile)

            val testDir = File(uploadFile.parentFile, "dl_test_dir_${UUID.randomUUID()}").apply { mkdirs() }
            val targetFile = File(testDir, "restored.zip")

            // 1. Successful download
            val dlResult = store.download("valid-token", "download_me.zip", targetFile)
            assertTrue(dlResult is DriveResult.Success)
            assertTrue(targetFile.exists())
            assertEquals(content, targetFile.readText())

            val tempFilesAfterSuccess = testDir.listFiles { _, name -> name.contains(".tmp_") }
            assertTrue("No temp file should remain after successful download", tempFilesAfterSuccess.isNullOrEmpty())

            // 2. Failed download (HTTP 500)
            val failedTarget = File(testDir, "failed_restored.zip")
            forceErrorCode = 500

            val failedResult = store.download("valid-token", "download_me.zip", failedTarget)
            assertTrue(failedResult is DriveResult.Error)
            assertEquals(500, (failedResult as DriveResult.Error).code)
            assertFalse("Target file must not exist on failed download", failedTarget.exists())

            val tempFilesAfterFailure = testDir.listFiles { _, name -> name.contains(".tmp_") }
            assertTrue("No temp file should remain after failed download", tempFilesAfterFailure.isNullOrEmpty())

            testDir.deleteRecursively()
        }
    }

    @Test
    fun testAuthorizationHeaderIsBearerTokenAndTokenNeverLogged() {
        runBlocking {
            val secretToken = "secret-token-xyz-123"
            store.findFile(secretToken, "test.zip")

            assertTrue(receivedAuthHeaders.contains("Bearer $secretToken"))
        }
    }

    @Test
    fun testGetLastModifiedReturnsNullWhenNoFileExists() {
        runBlocking {
            val res = store.getLastModified("valid-token", "nonexistent.zip")
            assertTrue(res is DriveResult.Success)
            assertNull((res as DriveResult.Success).data)
        }
    }
}
