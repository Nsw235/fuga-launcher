package tv.fuga.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinksTest {
    @Test fun readsEscapedLinks() {
        val page = "href=\"https:\\/\\/x.net\\/12345678901234567890123.apk?a=1&amp;b=2\""
        assertEquals("https://x.net/12345678901234567890123.apk?a=1&b=2", Links.newest(Links.plain(page), "https://x\\.net/[^\"]+"))
    }

    @Test fun picksHighestVersionNotAlphabetical() {
        val page = "kiwix-3.9.1.apk kiwix-3.13.0.apk kiwix-3.13.0.apk.sha256 kiwix-3.2.apk"
        assertEquals("kiwix-3.13.0.apk", Links.newest(page, "kiwix-[0-9.]+\\.apk"))
        assertNull(Links.newest("rien", "kiwix-[0-9.]+\\.apk"))
    }
}
