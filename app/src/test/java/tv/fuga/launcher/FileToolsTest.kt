package tv.fuga.launcher

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileToolsTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun noms() {
        assertEquals("a_b_.txt", FileTools.safeName("a:b?.txt"))
        assertEquals("_", FileTools.safeName("..."))
        val d = tmp.newFolder()
        assertEquals("film.mkv", FileTools.freeName(d, "film.mkv").name)
        File(d, "film.mkv").createNewFile()
        File(d, "film (1).mkv").createNewFile()
        assertEquals("film (2).mkv", FileTools.freeName(d, "film.mkv").name)
        File(d, "photos").mkdir()
        assertEquals("photos (1)", FileTools.freeName(d, "photos").name)
    }

    @Test fun copieUnDossierSansToucherLoriginal() {
        val src = tmp.newFolder("src")
        File(src, "x/y").mkdirs()
        val data = ByteArray(700_000) { it.toByte() }
        File(src, "x/y/a.bin").writeBytes(data)
        File(src, "vide.txt").createNewFile()
        val to = tmp.newFolder("usb")
        var last = 0L
        val done = FileTools.copy(src, to, { false }) { last = it }
        assertEquals("src", done.name)
        assertArrayEquals(data, File(done, "x/y/a.bin").readBytes())
        assertTrue(File(done, "vide.txt").exists())
        assertEquals(700_000L, last)
        assertEquals("src (1)", FileTools.copy(src, to, { false }) {}.name)
        assertTrue(File(src, "x/y/a.bin").exists())
    }

    @Test fun arretEffaceLaCopiePartielle() {
        val f = tmp.newFile("gros.bin").apply { writeBytes(ByteArray(2_000_000)) }
        val to = tmp.newFolder("usb")
        var stop = false
        try {
            FileTools.copy(f, to, { stop }) { if (it > 500_000) stop = true }
            fail()
        } catch (_: FileTools.Stopped) { }
        assertEquals(0, to.listFiles()!!.size)
        assertTrue(f.exists())
        assertFalse(File(to, "gros.bin").exists())
    }
}
