package id.mahdan.app.drive

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody

class DriveException(val code: Int, message: String) : IOException(message) {
    /** Dengan scope drive.file, 404 juga berarti "berkas ada, tetapi belum dibuka lewat aplikasi ini". */
    val isNotGranted get() = code == 404 || code == 403
    val isRetryable get() = code == 401 || code == 429 || code >= 500
}

@Serializable
data class DriveFile(
    val id: String,
    val name: String = "",
    val mimeType: String = "",
    val createdTime: String? = null,
    val shared: Boolean = false,
    val appProperties: Map<String, String> = emptyMap(),
    val owners: List<DriveUser> = emptyList(),
)

@Serializable
data class DriveUser(val displayName: String? = null, val emailAddress: String? = null, val me: Boolean = false)

@Serializable
data class DriveComment(
    val id: String,
    val content: String = "",
    val createdTime: String? = null,
    val author: DriveUser? = null,
)

@Serializable
private data class FileList(val files: List<DriveFile> = emptyList(), val nextPageToken: String? = null)

@Serializable
private data class CommentList(val comments: List<DriveComment> = emptyList(), val nextPageToken: String? = null)

@Serializable
private data class NewFile(
    val name: String,
    val mimeType: String,
    val parents: List<String>? = null,
    val appProperties: Map<String, String>,
)

@Serializable
private data class MetaPatch(val name: String, val appProperties: Map<String, String>)

@Serializable
private data class NewPermission(val type: String, val role: String, val emailAddress: String)

@Serializable
private data class NewComment(val content: String)

/** Bagian Drive API v3 yang dipakai Mahdan. Cukup dengan scope drive.file. */
class DriveApi(
    client: OkHttpClient,
    private val token: suspend () -> String,
    private val base: HttpUrl = "https://www.googleapis.com/".toHttpUrl(),
) {
    private val http = client.newBuilder()
        .writeTimeout(2, TimeUnit.MINUTES)
        .readTimeout(2, TimeUnit.MINUTES)
        .build()
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun ensureFolder(): String {
        val existing = list("appProperties has { key='$KEY' and value='$FOLDER' } and trashed = false")
        existing.firstOrNull()?.let { return it.id }
        val folder = NewFile("Mahdan", "application/vnd.google-apps.folder", appProperties = mapOf(KEY to FOLDER))
        return post<NewFile, DriveFile>(url("drive/v3/files") { addQueryParameter("fields", "id") }, folder).id
    }

    /** Semua setoran milik pengguna ini, untuk pemulihan di HP baru. */
    suspend fun listSetoran(): List<DriveFile> =
        list("appProperties has { key='$KEY' and value='$SETORAN' } and 'me' in owners and trashed = false")

    private suspend fun list(query: String): List<DriveFile> {
        val out = mutableListOf<DriveFile>()
        var page: String? = null
        do {
            val result = get<FileList>(
                url("drive/v3/files") {
                    addQueryParameter("q", query)
                    addQueryParameter("fields", "nextPageToken,files($FILE_FIELDS)")
                    addQueryParameter("pageSize", "100")
                    page?.let { addQueryParameter("pageToken", it) }
                },
            )
            out += result.files
            page = result.nextPageToken
        } while (page != null)
        return out
    }

    suspend fun upload(file: File, name: String, folderId: String, properties: Map<String, String>): DriveFile {
        val meta = NewFile(name, AUDIO_TYPE, listOf(folderId), properties + (KEY to SETORAN))
        val start = Request.Builder()
            .url(
                url("upload/drive/v3/files") {
                    addQueryParameter("uploadType", "resumable")
                    addQueryParameter("fields", FILE_FIELDS)
                },
            )
            .header("X-Upload-Content-Type", AUDIO_TYPE)
            .header("X-Upload-Content-Length", file.length().toString())
            .post(json.encodeToString(meta).toRequestBody(jsonType))
        val session = call(start) { it.header("Location") } ?: throw IOException("Drive tidak memberi alamat unggah")
        val put = Request.Builder().url(session).put(file.asRequestBody(AUDIO_TYPE.toMediaType()))
        return json.decodeFromString(call(put) { it.body.string() })
    }

    suspend fun getFile(id: String): DriveFile =
        get(url("drive/v3/files/$id") { addQueryParameter("fields", FILE_FIELDS) })

    suspend fun download(id: String, target: File) {
        val partial = File(target.path + ".part")
        val request = Request.Builder().url(url("drive/v3/files/$id") { addQueryParameter("alt", "media") }).get()
        try {
            call(request) { response ->
                partial.outputStream().use { response.body.byteStream().copyTo(it) }
            }
            if (!partial.renameTo(target)) throw IOException("Rekaman tidak bisa disimpan")
        } finally {
            partial.delete()
        }
    }

    /** Peran "commenter": pembimbing bisa mendengar dan berkomentar, tidak bisa mengubah rekaman. */
    suspend fun shareWithMentor(fileId: String, email: String, message: String) {
        val url = url("drive/v3/files/$fileId/permissions") {
            addQueryParameter("sendNotificationEmail", "true")
            addQueryParameter("emailMessage", message)
            addQueryParameter("fields", "id")
        }
        call(jsonPost(url, NewPermission("user", "commenter", email))) { }
    }

    suspend fun listComments(fileId: String): List<DriveComment> {
        val out = mutableListOf<DriveComment>()
        var page: String? = null
        do {
            val result = get<CommentList>(
                url("drive/v3/files/$fileId/comments") {
                    addQueryParameter("fields", "nextPageToken,comments($COMMENT_FIELDS)")
                    addQueryParameter("pageSize", "100")
                    page?.let { addQueryParameter("pageToken", it) }
                },
            )
            out += result.comments
            page = result.nextPageToken
        } while (page != null)
        return out
    }

    suspend fun createComment(fileId: String, content: String): DriveComment =
        post(
            url("drive/v3/files/$fileId/comments") { addQueryParameter("fields", COMMENT_FIELDS) },
            NewComment(content),
        )

    suspend fun updateMeta(fileId: String, name: String, properties: Map<String, String>) {
        val body = json.encodeToString(MetaPatch(name, properties)).toRequestBody(jsonType)
        call(Request.Builder().url(url("drive/v3/files/$fileId") {}).patch(body)) { }
    }

    suspend fun trash(fileId: String) {
        val body = """{"trashed":true}""".toRequestBody(jsonType)
        call(Request.Builder().url(url("drive/v3/files/$fileId") {}).patch(body)) { }
    }

    private fun url(path: String, block: HttpUrl.Builder.() -> Unit) =
        base.newBuilder().addPathSegments(path).apply(block).build()

    private suspend inline fun <reified T> get(url: HttpUrl): T =
        json.decodeFromString(call(Request.Builder().url(url).get()) { it.body.string() })

    private inline fun <reified B> jsonPost(url: HttpUrl, body: B): Request.Builder {
        val content: RequestBody = json.encodeToString(body).toRequestBody(jsonType)
        return Request.Builder().url(url).post(content)
    }

    private suspend inline fun <reified B, reified T> post(url: HttpUrl, body: B): T =
        json.decodeFromString(call(jsonPost(url, body)) { it.body.string() })

    private suspend fun <T> call(request: Request.Builder, read: (okhttp3.Response) -> T): T {
        val authorized = request.header("Authorization", "Bearer ${token()}").build()
        return withContext(Dispatchers.IO) {
            http.newCall(authorized).execute().use {
                if (!it.isSuccessful) throw DriveException(it.code, "Google Drive menjawab HTTP ${it.code}")
                read(it)
            }
        }
    }

    private companion object {
        const val KEY = "mahdan"
        const val FOLDER = "folder"
        const val SETORAN = "setoran"
        const val AUDIO_TYPE = "audio/mp4"
        const val FILE_FIELDS = "id,name,mimeType,createdTime,shared,appProperties,owners(displayName,emailAddress,me)"
        const val COMMENT_FIELDS = "id,content,createdTime,author(displayName,me)"
    }
}
