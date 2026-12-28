package com.spendember.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionsTest {
    @Test
    fun comparesNumbersNotLetters() {
        assertTrue(isNewer("0.10.0", than = "0.9.9"))
        assertTrue(isNewer("1.0.0", than = "0.99.99"))
        assertFalse(isNewer("0.2.9", than = "0.3.0"))
    }

    @Test
    fun theSameVersionIsNotNewer() = assertFalse(isNewer("v0.3.0", than = "0.3.0"))

    @Test
    fun anythingElseIsNeverNewer() {
        assertEquals(listOf(0, 3, 0), versionOf("v0.3.0"))
        listOf("0.3", "0.3.0-beta", "latest", "99999999999.0.0").forEach {
            assertNull(it, versionOf(it))
            assertFalse(it, isNewer(it, than = "0.1.0"))
        }
    }

    @Test
    fun aPrivateProjectIsExplained() = assertTrue("private" in ReleaseClient.problem(404))
}
