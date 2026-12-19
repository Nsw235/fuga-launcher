package tv.fuga.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LawQueryTest {
    @Test fun articleNumbers() {
        assertEquals("l3121-27", LawQuery.articleKey("L. 3121-27"))
        assertEquals("1240", LawQuery.articleKey("article 1240"))
        assertNull(LawQuery.articleKey("congés payés"))
        assertNull(LawQuery.articleKey("12 mois"))
    }

    @Test fun fullText() {
        assertEquals("conges* payes*", LawQuery.match("Congés payés"))
        assertEquals("indemnite*", LawQuery.match("l'indemnité"))
        assertNull(LawQuery.match(" ' \" * "))
    }

    @Test fun snippetKeepsTheWord() {
        val body = "a".repeat(50) + " mot ".repeat(30) + "Les congés payés sont dus."
        assertTrue(LawQuery.snippet(body, "conges").contains("congés"))
        assertEquals("court", LawQuery.snippet("court", "absent"))
    }
}
