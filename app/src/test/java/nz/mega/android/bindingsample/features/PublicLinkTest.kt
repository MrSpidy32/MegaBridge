package nz.mega.android.bindingsample.features

import org.junit.Assert.*
import org.junit.Test

class PublicLinkTest {
    @Test fun acceptsModernAndLegacyLinksWithoutLosingKeys() {
        val file = PublicLink.parse(" https://mega.nz/file/abc#secret_key ")!!
        assertFalse(file.isFolder)
        assertEquals("https://mega.nz/file/abc#secret_key", file.url)
        assertTrue(PublicLink.parse("https://mega.nz/folder/abc#key")!!.isFolder)
        assertTrue(PublicLink.parse("https://mega.co.nz/#F!abc!key")!!.isFolder)
        assertFalse(PublicLink.parse("https://mega.nz/#!abc!key")!!.isFolder)
    }
    @Test fun rejectsUntrustedHostsMissingKeysAndUnsupportedPages() {
        listOf("http://mega.nz/file/a#key", "https://mega.nz.evil.test/file/a#key",
            "https://mega.nz@evil.test/file/a#key", "https://user@mega.nz/file/a#key",
            "https://mega.nz:8080/file/a#key", "https://mega.nz/file/a",
            "https://mega.nz/#P!password", "not a url").forEach { assertNull(it, PublicLink.parse(it)) }
    }
}
