package com.personal.tunog.drive

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

const val FOLDER_MIME = "application/vnd.google-apps.folder"

data class DriveFile(
    val id: String,
    val name: String,
    val mimeType: String,
    val size: Long,
    val modified: String,
) {
    val isFolder get() = mimeType == FOLDER_MIME
}

/** Minimal Drive v3 REST client. All calls are blocking. */
class DriveClient(private val auth: DriveAuth) {

    fun listChildren(folderId: String): List<DriveFile> {
        val out = mutableListOf<DriveFile>()
        var pageToken: String? = null
        do {
            val q = enc("'$folderId' in parents and trashed = false")
            val fields = enc("nextPageToken,files(id,name,mimeType,size,modifiedTime)")
            var url = "$API/files?q=$q&fields=$fields&pageSize=1000&orderBy=name"
            if (pageToken != null) url += "&pageToken=" + enc(pageToken)
            val json = JSONObject(String(request(url), Charsets.UTF_8))
            val files = json.optJSONArray("files") ?: JSONArray()
            for (i in 0 until files.length()) {
                val f = files.getJSONObject(i)
                out += DriveFile(
                    id = f.getString("id"),
                    name = f.getString("name"),
                    mimeType = f.getString("mimeType"),
                    size = f.optString("size", "0").toLongOrNull() ?: 0L,
                    modified = f.optString("modifiedTime"),
                )
            }
            pageToken = json.optString("nextPageToken").ifEmpty { null }
        } while (pageToken != null)
        return out
    }

    fun download(fileId: String, maxBytes: Int = 16 shl 20): ByteArray = request(mediaUrl(fileId), maxBytes)

    /** Bytes [start, start+length) of a file (fewer if the file ends first). */
    fun downloadRange(fileId: String, start: Long, length: Int): ByteArray =
        request(mediaUrl(fileId), length, range = "bytes=$start-${start + length - 1}")

    private fun request(url: String, maxBytes: Int = Int.MAX_VALUE, retry: Boolean = true, range: String? = null): ByteArray {
        val token = auth.tokenBlocking() ?: throw IOException("Google Drive is not connected")
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("Authorization", "Bearer $token")
        if (range != null) c.setRequestProperty("Range", range)
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        try {
            val code = c.responseCode
            if (code == 401 && retry) {
                auth.invalidate()
                return request(url, maxBytes, false, range)
            }
            if (code !in 200..299) {
                val body = c.errorStream?.bufferedReader()?.use { it.readText() }?.take(300) ?: ""
                throw IOException("Drive HTTP $code $body")
            }
            return c.inputStream.use { readLimited(it, maxBytes) }
        } finally {
            c.disconnect()
        }
    }

    private fun readLimited(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        while (out.size() < maxBytes) {
            val n = input.read(buf, 0, minOf(buf.size, maxBytes - out.size()))
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    companion object {
        const val API = "https://www.googleapis.com/drive/v3"
        fun mediaUrl(fileId: String) = "$API/files/$fileId?alt=media"
    }
}
