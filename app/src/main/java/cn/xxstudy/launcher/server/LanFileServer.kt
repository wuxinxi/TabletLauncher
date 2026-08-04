package cn.xxstudy.launcher.server

import android.content.Context
import android.os.Environment
import android.util.Log
import fi.iki.elonen.NanoHTTPD
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LanFileServer(private val context: Context, port: Int = 8080) : NanoHTTPD(port) {

    companion object {
        private const val TAG = "LanFileServer"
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
            uri.startsWith("/preview/") -> handlePreview(uri)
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
        try {
            session.parseBody(files)
            
            // Fix Chinese encoding by passing name in query parameter instead of multipart header
            val originalFileName = session.parameters["name"]?.firstOrNull()?.let {
                URLDecoder.decode(it, "UTF-8")
            }
            
            if (originalFileName.isNullOrEmpty()) {
                return jsonResponse(Response.Status.BAD_REQUEST, "No file name provided")
            }
            
            val tempFilePath = files["file"]
            if (tempFilePath == null) {
                return jsonResponse(Response.Status.BAD_REQUEST, "Failed to receive file")
            }

            val savedFile = saveFileToPublicDirectory(tempFilePath, originalFileName)
            if (savedFile != null) {
                return jsonResponse(Response.Status.OK, "File saved successfully: ${savedFile.name}")
            } else {
                return jsonResponse(Response.Status.INTERNAL_ERROR, "Failed to copy file to storage")
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Upload error", e)
            return jsonResponse(Response.Status.INTERNAL_ERROR, "Upload failed: ${e.message}")
        }
    }
    
    private fun handleListFiles(): Response {
        val jsonArray = JSONArray()
        try {
            val dirs = listOf(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            )
            
            for (dir in dirs) {
                val targetDir = File(dir, "TangRen")
                if (targetDir.exists() && targetDir.isDirectory) {
                    targetDir.listFiles()?.sortedByDescending { it.lastModified() }?.forEach { file ->
                        val obj = JSONObject()
                        obj.put("name", file.name)
                        obj.put("size", file.length())
                        obj.put("time", file.lastModified())
                        obj.put("url", "/preview/${file.name}")
                        jsonArray.put(obj)
                    }
                }
            }
            return newFixedLengthResponse(Response.Status.OK, "application/json", jsonArray.toString())
        } catch (e: Exception) {
            return jsonResponse(Response.Status.INTERNAL_ERROR, "Failed to list files")
        }
    }
    
    private fun handleDeleteFile(session: IHTTPSession): Response {
        try {
            val params = session.parameters
            val rawFileName = params["name"]?.firstOrNull()?.let { URLDecoder.decode(it, "UTF-8") }
            if (rawFileName.isNullOrEmpty()) {
                return jsonResponse(Response.Status.BAD_REQUEST, "No file name provided")
            }
            
            // Prevent directory traversal attacks
            val fileName = File(rawFileName).name
            
            val dirs = listOf(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            )
            
            var deleted = false
            for (dir in dirs) {
                val targetDir = File(dir, "TangRen")
                val targetFile = File(targetDir, fileName)
                if (targetFile.exists() && targetFile.isFile) {
                    if (targetFile.delete()) {
                        deleted = true
                        // Notify MediaScanner to remove it
                        android.media.MediaScannerConnection.scanFile(
                            context, arrayOf(targetFile.absolutePath), null, null
                        )
                        break
                    }
                }
            }
            
            if (deleted) {
                return jsonResponse(Response.Status.OK, "Deleted successfully")
            } else {
                return jsonResponse(Response.Status.NOT_FOUND, "File not found or failed to delete")
            }
        } catch (e: Exception) {
            return jsonResponse(Response.Status.INTERNAL_ERROR, "Delete failed: ${e.message}")
        }
    }
    
    private fun handlePreview(uri: String): Response {
        try {
            val rawFileName = URLDecoder.decode(uri.substringAfter("/preview/"), "UTF-8")
            // Prevent directory traversal attacks
            val fileName = File(rawFileName).name
            val dirs = listOf(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            )
            for (dir in dirs) {
                val targetFile = File(File(dir, "TangRen"), fileName)
                if (targetFile.exists() && targetFile.isFile) {
                    val mime = getMimeTypeForFile(uri)
                    return newChunkedResponse(Response.Status.OK, mime, FileInputStream(targetFile))
                }
            }
            return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "File not found")
        } catch (e: Exception) {
            return newFixedLengthResponse(Response.Status.INTERNAL_ERROR, MIME_PLAINTEXT, "Error reading file")
        }
    }

    private fun saveFileToPublicDirectory(tempFilePath: String, originalName: String): File? {
        val lowerName = originalName.lowercase(Locale.getDefault())
        val isVideo = lowerName.endsWith(".mp4") || lowerName.endsWith(".mkv") || lowerName.endsWith(".avi")
        val isImage = lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") || lowerName.endsWith(".png") || lowerName.endsWith(".gif")
        
        val publicDirType = when {
            isVideo -> Environment.DIRECTORY_MOVIES
            isImage -> Environment.DIRECTORY_PICTURES
            else -> Environment.DIRECTORY_DOWNLOADS
        }
        
        val publicDir = Environment.getExternalStoragePublicDirectory(publicDirType)
        val targetDir = File(publicDir, "TangRen")
        if (!targetDir.exists()) {
            targetDir.mkdirs()
        }
        
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val nameWithoutExt = originalName.substringBeforeLast(".")
        val ext = originalName.substringAfterLast(".", "")
        // Fallback in case of no extension
        val targetFileName = if (ext.isNotEmpty()) "${nameWithoutExt}_$timestamp.$ext" else "${nameWithoutExt}_$timestamp"
        
        val targetFile = File(targetDir, targetFileName)
        
        return try {
            val tempFile = File(tempFilePath)
            FileInputStream(tempFile).use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output)
                }
            }
            android.media.MediaScannerConnection.scanFile(
                context, arrayOf(targetFile.absolutePath), null, null
            )
            targetFile
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save file: $originalName", e)
            null
        }
    }

    private fun jsonResponse(status: Response.IStatus, message: String): Response {
        val json = "{\"message\":\"$message\"}"
        return newFixedLengthResponse(status, "application/json", json)
    }
}
