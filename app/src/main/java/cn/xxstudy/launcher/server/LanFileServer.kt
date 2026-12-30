package cn.xxstudy.launcher.server

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.util.Log
import android.webkit.MimeTypeMap
import fi.iki.elonen.NanoHTTPD
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.util.Locale

class LanFileServer(private val context: Context, port: Int = 8080) : NanoHTTPD(port) {

    companion object {
        private const val TAG = "LanFileServer"
        private const val SUB_DIRECTORY = "TangRen"
        private const val PREVIEW_PREFIX = "/preview/"
        private const val MIME_BINARY = "application/octet-stream"
    }

    private val storage = LanFileStorage { category ->
        File(Environment.getExternalStoragePublicDirectory(publicDirectoryType(category)), SUB_DIRECTORY)
    }

    private fun publicDirectoryType(category: LanFileCategory): String = when (category) {
        LanFileCategory.VIDEO -> Environment.DIRECTORY_MOVIES
        LanFileCategory.IMAGE -> Environment.DIRECTORY_PICTURES
        LanFileCategory.AUDIO -> Environment.DIRECTORY_MUSIC
        LanFileCategory.DOCUMENT -> Environment.DIRECTORY_DOCUMENTS
        LanFileCategory.OTHER -> Environment.DIRECTORY_DOWNLOADS
    }

    override fun serve(session: IHTTPSession): Response {
        val uri = session.uri

        return when {
            uri == "/" || uri == "/index.html" -> serveAsset("web/index.html", "text/html; charset=UTF-8")
            uri == "/style.css" -> serveAsset("web/style.css", "text/css; charset=UTF-8")
            uri == "/script.js" -> serveAsset("web/script.js", "application/javascript; charset=UTF-8")
            uri == "/api/upload" && session.method == Method.POST -> handleUpload(session)
            uri == "/api/files" && session.method == Method.GET -> handleListFiles()
            uri == "/api/delete" && session.method == Method.POST -> handleDeleteFile(session)
            uri.startsWith(PREVIEW_PREFIX) -> handlePreview(uri)
            else -> newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "404 Not Found")
        }
    }

    private fun serveAsset(assetPath: String, mimeType: String): Response {
        return try {
            val text = context.assets.open(assetPath).bufferedReader().use { it.readText() }
            newFixedLengthResponse(Response.Status.OK, mimeType, text)
        } catch (e: Exception) {
            newFixedLengthResponse(Response.Status.INTERNAL_ERROR, MIME_PLAINTEXT, "Error loading asset: ${e.message}")
        }
    }

    private fun handleUpload(session: IHTTPSession): Response {
        val files = mutableMapOf<String, String>()
        return try {
            session.parseBody(files)

            // 文件名通过查询参数传递以避免 multipart 头的中文乱码。
            // NanoHTTPD 已完成 URL 解码，再次解码会破坏含 + 或 % 的文件名。
            val originalFileName = queryParam(session, "name")
            if (originalFileName.isNullOrEmpty()) {
                return jsonResponse(Response.Status.BAD_REQUEST, "No file name provided")
            }

            val tempFilePath = files["file"]
                ?: return jsonResponse(Response.Status.BAD_REQUEST, "Failed to receive file")

            val savedFile = storage.save(File(tempFilePath), originalFileName)
            notifyMediaScanner(savedFile)
            jsonResponse(Response.Status.OK, "File saved successfully: ${savedFile.name}")
        } catch (e: Exception) {
            Log.e(TAG, "Upload error", e)
            jsonResponse(Response.Status.INTERNAL_ERROR, "Upload failed: ${e.message}")
        }
    }

    private fun handleListFiles(): Response {
        return try {
            val jsonArray = JSONArray()
            storage.list().forEach { (location, file) ->
                jsonArray.put(
                    JSONObject()
                        .put("name", file.name)
                        .put("size", file.length())
                        .put("time", file.lastModified())
                        .put("dir", location.key)
                        .put("type", LanFileCategory.fromFileName(file.name).key)
                        .put("previewable", isInlineSafe(mimeTypeOf(file)))
                        .put("url", "$PREVIEW_PREFIX${location.key}/${Uri.encode(file.name)}")
                )
            }
            newFixedLengthResponse(Response.Status.OK, "application/json", jsonArray.toString())
        } catch (e: Exception) {
            Log.e(TAG, "List files error", e)
            jsonResponse(Response.Status.INTERNAL_ERROR, "Failed to list files")
        }
    }

    private fun handleDeleteFile(session: IHTTPSession): Response {
        return try {
            val fileName = queryParam(session, "name")
            val location = LanFileCategory.fromKey(queryParam(session, "dir"))
            if (fileName.isNullOrEmpty() || location == null) {
                return jsonResponse(Response.Status.BAD_REQUEST, "Invalid file name or directory")
            }

            val file = storage.find(location, fileName)
            if (file != null && file.delete()) {
                notifyMediaScanner(file)
                jsonResponse(Response.Status.OK, "Deleted successfully")
            } else {
                jsonResponse(Response.Status.NOT_FOUND, "File not found or failed to delete")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Delete error", e)
            jsonResponse(Response.Status.INTERNAL_ERROR, "Delete failed: ${e.message}")
        }
    }

    /** 路径格式：/preview/{目录分类}/{文件名}，uri 已由 NanoHTTPD 解码 */
    private fun handlePreview(uri: String): Response {
        return try {
            val path = uri.removePrefix(PREVIEW_PREFIX)
            val file = LanFileCategory.fromKey(path.substringBefore('/'))
                ?.let { storage.find(it, path.substringAfter('/', "")) }
                ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "File not found")

            val mimeType = mimeTypeOf(file)
            newFixedLengthResponse(Response.Status.OK, mimeType, FileInputStream(file), file.length()).apply {
                addHeader("X-Content-Type-Options", "nosniff")
                // HTML、SVG 等可执行脚本的文件只允许下载，避免在本站点内运行
                val disposition = if (isInlineSafe(mimeType)) "inline" else "attachment"
                addHeader("Content-Disposition", "$disposition; filename*=UTF-8''${Uri.encode(file.name)}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Preview error", e)
            newFixedLengthResponse(Response.Status.INTERNAL_ERROR, MIME_PLAINTEXT, "Error reading file")
        }
    }

    private fun queryParam(session: IHTTPSession, key: String): String? =
        session.parameters[key]?.firstOrNull()

    private fun mimeTypeOf(file: File): String =
        MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(file.extension.lowercase(Locale.ROOT))
            ?: MIME_BINARY

    /** 浏览器可直接打开且不会执行脚本的类型 */
    private fun isInlineSafe(mimeType: String): Boolean = when {
        mimeType == "image/svg+xml" -> false
        mimeType == "application/pdf" -> true
        else -> mimeType.startsWith("image/") || mimeType.startsWith("video/") || mimeType.startsWith("audio/")
    }

    private fun notifyMediaScanner(file: File) {
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
    }

    private fun jsonResponse(status: Response.IStatus, message: String): Response {
        val json = JSONObject().put("message", message).toString()
        return newFixedLengthResponse(status, "application/json", json)
    }
}
