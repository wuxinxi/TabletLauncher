package cn.xxstudy.launcher.server

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 闪传文件分类，决定文件的存放目录。
 * @property key 与网页端交互使用的标识
 */
enum class LanFileCategory(val key: String, private val extensions: Set<String>) {
    VIDEO("video", setOf("mp4", "mkv", "avi", "mov", "webm", "m4v", "3gp", "flv", "wmv", "mpg", "mpeg")),
    IMAGE("image", setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif")),
    AUDIO("audio", setOf("mp3", "wav", "flac", "aac", "m4a", "ogg", "opus", "wma", "amr", "mid")),
    DOCUMENT(
        "document",
        setOf(
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "wps", "et", "dps",
            "odt", "ods", "odp", "txt", "md", "csv", "rtf", "epub", "mobi"
        )
    ),

    /** 安装包、压缩包及所有未识别类型 */
    OTHER("other", emptySet());

    companion object {
        fun fromFileName(fileName: String): LanFileCategory {
            val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            return values().firstOrNull { ext in it.extensions } ?: OTHER
        }

        fun fromKey(key: String?): LanFileCategory? = values().firstOrNull { it.key == key }
    }
}

/**
 * 闪传文件的存取。
 * @param directoryOf 返回某个分类对应的存放目录
 */
class LanFileStorage(private val directoryOf: (LanFileCategory) -> File) {

    /** @property location 文件实际所在目录的分类，预览和删除时据此定位 */
    data class StoredFile(val location: LanFileCategory, val file: File)

    /** 列出所有分类目录下的文件，最新的在前 */
    fun list(): List<StoredFile> = LanFileCategory.values()
        .flatMap { category ->
            directoryOf(category).listFiles().orEmpty()
                .filter { it.isFile }
                .map { StoredFile(category, it) }
        }
        .sortedByDescending { it.file.lastModified() }

    /** 查找已存在的文件；名称中含路径时视为非法，返回 null */
    fun find(location: LanFileCategory, fileName: String): File? {
        if (fileName.isBlank() || File(fileName).name != fileName) return null
        return File(directoryOf(location), fileName).takeIf { it.isFile }
    }

    /**
     * 将临时文件保存到对应分类目录，文件名追加时间戳，重名时再追加序号。
     * @throws java.io.IOException 目录不可用或写入失败
     */
    fun save(source: File, originalName: String): File {
        val safeName = sanitizeFileName(originalName)
        val directory = directoryOf(LanFileCategory.fromFileName(safeName))
        directory.mkdirs()

        val target = createUniqueFile(directory, safeName)
        try {
            source.inputStream().use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
        } catch (e: Exception) {
            // 不留下写了一半的文件
            target.delete()
            throw e
        }
        return target
    }

    private fun createUniqueFile(directory: File, safeName: String): File {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())
        val dotIndex = safeName.lastIndexOf('.')
        // 以点开头且没有其他点的名称（如 .gitignore）按无扩展名处理
        val baseName = if (dotIndex > 0) safeName.substring(0, dotIndex) else safeName
        val extension = if (dotIndex > 0) safeName.substring(dotIndex) else ""

        var index = 0
        while (true) {
            val suffix = if (index == 0) "" else "_$index"
            val candidate = File(directory, "${baseName}_$timestamp$suffix$extension")
            // createNewFile 是原子操作，并发上传同名文件时不会互相覆盖
            if (candidate.createNewFile()) return candidate
            index++
        }
    }

    companion object {
        private val ILLEGAL_CHARS = Regex("[\\x00-\\x1f\\x7f:*?\"<>|]")

        /** 只保留文件名部分并替换非法字符，防止写到目标目录之外 */
        fun sanitizeFileName(name: String): String {
            val baseName = name.replace('\\', '/').substringAfterLast('/')
                .replace(ILLEGAL_CHARS, "_")
                .trim()
                .trimEnd('.')
            return baseName.ifEmpty { "file" }
        }
    }
}
