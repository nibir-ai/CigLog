package dev.nibir.ciglog

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

class UpdateTest {
    private val sha = "sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
    private val release = UpdateRelease("1.2.10", 3, sha)

    @Test fun compareNumericReleasesAndRejectDowngrades() {
        assertTrue(isNewer("1.2.10", "1.2.9"))
        assertTrue(isNewer("1.10.0", "1.9.15"))
        assertTrue(isNewer("2.0.0", "1.99.99"))
        assertFalse(isNewer("1.2.1", "1.2.1"))
        assertFalse(isNewer("1.2.0", "1.2.1"))
        assertFalse(isNewer("1.9.9", "1.10.0"))
        assertEquals("https://github.com/nibir-ai/CigLog/releases/download/v1.2.10/CigLog.apk", release.url)
    }

    @Test fun rejectBadTagsAndMissingOrUnsafeMetadata() {
        for (bad in listOf("1.3.0-beta", "2.x", "../1.2.3", "1.2.3/other")) {
            assertThrows(IllegalArgumentException::class.java) { release.copy(version = bad) }
        }
        assertThrows(IllegalArgumentException::class.java) { release.copy(bytes = 0) }
        assertThrows(IllegalArgumentException::class.java) { release.copy(bytes = Long.MAX_VALUE) }
        assertThrows(IllegalArgumentException::class.java) { release.copy(digest = "") }
    }

    @Test fun updateMustMatchLengthAndDigest() {
        val output = ByteArrayOutputStream()
        var progress = 0
        release.copyVerified("abc".byteInputStream(), output) { progress = it }
        assertEquals(100, progress)
        assertEquals("abc", output.toString("UTF-8"))
        for (bad in listOf("ab", "abd", "abcd")) {
            assertThrows(InvalidUpdate::class.java) {
                release.copyVerified(bad.byteInputStream(), ByteArrayOutputStream()) {}
            }
        }
    }

    @Test fun foregroundChecksAreOptInAndThrottled() {
        assertFalse(checkDue(false, 0, 100000000))
        assertTrue(checkDue(true, 0, 100))
        assertFalse(checkDue(true, 1000, 86400999))
        assertTrue(checkDue(true, 1000, 86401000))
        assertTrue(checkDue(true, 1000, 500))
    }
}
