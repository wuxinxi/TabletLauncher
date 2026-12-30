package cn.xxstudy.launcher.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LanFileStorageTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var root: File
    private lateinit var storage: LanFileStorage

    @Before
    fun setUp() {
        root = temp.newFolder("storage")
        storage = LanFileStorage { File(root, it.key) }
    }

    private fun upload(name: String, content: String = "data"): File =
        storage.save(temp.newFile().apply { writeText(content) }, name)

    @Test
    fun `按扩展名分类且忽略大小写`() {
        val expected = mapOf(
            "a.MP4" to LanFileCategory.VIDEO,
            "a.mkv" to LanFileCategory.VIDEO,
            "a.avi" to LanFileCategory.VIDEO,
            "a.JPG" to LanFileCategory.IMAGE,
            "a.jpeg" to LanFileCategory.IMAGE,
            "a.png" to LanFileCategory.IMAGE,
            "a.gif" to LanFileCategory.IMAGE,
            "a.mp3" to LanFileCategory.AUDIO,
            "课件.pptx" to LanFileCategory.DOCUMENT,
            "a.pdf" to LanFileCategory.DOCUMENT,
            "a.apk" to LanFileCategory.OTHER,
            "a.tar.gz" to LanFileCategory.OTHER,
            "a.unknown" to LanFileCategory.OTHER,
            "README" to LanFileCategory.OTHER
        )
        expected.forEach { (name, category) ->
            assertEquals(name, category, LanFileCategory.fromFileName(name))
        }
    }

    @Test
    fun `保存到对应目录并保留内容和扩展名`() {
        val saved = upload("课件.pdf", "hello")
        assertEquals(File(root, "document"), saved.parentFile)
        assertTrue(saved.name.matches(Regex("课件_\\d{8}_\\d{6}\\.pdf")))
        assertEquals("hello", saved.readText())
    }

    @Test
    fun `特殊字符文件名可保存并再次找到`() {
        listOf("C++ 100%.pdf", "a#b&c.zip", "it's.txt", ".gitignore", "README").forEach { name ->
            val saved = upload(name)
            val location = LanFileCategory.fromFileName(saved.name)
            assertEquals(name, saved, storage.find(location, saved.name))
        }
    }

    @Test
    fun `同名文件不会互相覆盖`() {
        val first = upload("a.zip", "1")
        val second = upload("a.zip", "2")
        assertNotEquals(first, second)
        assertEquals("1", first.readText())
        assertEquals("2", second.readText())
    }

    @Test
    fun `上传文件名不能逃出目标目录`() {
        listOf("../../evil.apk", "..\\..\\evil.apk", "/etc/evil.apk", "..", "").forEach { name ->
            assertEquals(name, File(root, "other").canonicalFile, upload(name).canonicalFile.parentFile)
        }
    }

    @Test
    fun `查找时拒绝路径穿越`() {
        val saved = upload("a.pdf")
        assertNotNull(storage.find(LanFileCategory.DOCUMENT, saved.name))
        upload("b.zip")
        assertNull(storage.find(LanFileCategory.OTHER, "../document/${saved.name}"))
        assertNull(storage.find(LanFileCategory.OTHER, ".."))
        assertNull(storage.find(LanFileCategory.OTHER, ""))
    }

    @Test
    fun `列表包含所有目录并按时间倒序`() {
        val names = listOf("a.mp4", "a.png", "a.mp3", "a.pdf", "a.apk")
        val saved = names.mapIndexed { index, name ->
            upload(name).apply { setLastModified(1_000_000L + index * 10_000L) }
        }
        val listed = storage.list()
        assertEquals(saved.reversed(), listed.map { it.file })
        assertEquals(LanFileCategory.values().toSet(), listed.map { it.location }.toSet())
    }
}
