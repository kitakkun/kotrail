package com.kitakkun.kotrail.fir

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DiagnosticIdsTest {
    @Test
    fun `every renamed id leads to a current or a removed id and is no longer one itself`() {
        for ((old, new) in KotrailDiagnostics.RENAMED) {
            assertTrue(old.startsWith(KotrailDiagnostics.PREFIX), old)
            assertFalse(old in DiagnosticIds.current, "$old is still a current id")
            if (DiagnosticIds.isRemoved(old)) continue
            val newest = DiagnosticIds.renamedTo(old)
            assertTrue(newest in DiagnosticIds.current, "$old -> $new leads to $newest, which is no current id")
        }
    }

    @Test
    fun `every removed id is neither current nor renamed`() {
        for (removed in KotrailDiagnostics.REMOVED) {
            assertTrue(removed.startsWith(KotrailDiagnostics.PREFIX), removed)
            assertFalse(removed in DiagnosticIds.current, "$removed is still a current id")
            assertFalse(removed in KotrailDiagnostics.RENAMED, "$removed is renamed, not removed")
        }
    }

    @Test
    fun `a removed id is removed with a severity suffix too, and no other id is`() {
        assertTrue(DiagnosticIds.isRemoved("KOTRAIL_FIRE_AND_FORGET_LAUNCH"))
        assertTrue(DiagnosticIds.isRemoved("KOTRAIL_FIRE_AND_FORGET_LAUNCH_WARNING"))
        assertNull(DiagnosticIds.renamedTo("KOTRAIL_FIRE_AND_FORGET_LAUNCH"))
        assertFalse(DiagnosticIds.isRemoved("KOTRAIL_MUTATED_OUTSIDE_OWNER"))
        assertFalse(DiagnosticIds.isRemoved("KOTRAIL_STATE_WRITTEN_OUTSIDE_OWNER"))
        assertFalse(DiagnosticIds.isRemoved("KOTRAIL_NO_SUCH_CHECK"))
    }

    @Test
    fun `the current ids are every diagnostic's base name and its name at the other severity`() {
        assertTrue("KOTRAIL_MUTATED_OUTSIDE_OWNER" in DiagnosticIds.current)
        assertTrue("KOTRAIL_MUTATED_OUTSIDE_OWNER_WARNING" in DiagnosticIds.current)
        assertFalse("KOTRAIL_MUTATED_OUTSIDE_OWNER_ERROR" in DiagnosticIds.current)
        assertTrue("KOTRAIL_WINDOW_INSETS_HANDLING_UNVERIFIABLE_ERROR" in DiagnosticIds.current)
    }

    @Test
    fun `a renamed id becomes the new one, with its severity suffix`() {
        assertEquals("KOTRAIL_MUTATED_OUTSIDE_OWNER", DiagnosticIds.renamedTo("KOTRAIL_STATE_WRITTEN_OUTSIDE_OWNER"))
        assertEquals("KOTRAIL_MUTATED_OUTSIDE_OWNER_WARNING", DiagnosticIds.renamedTo("KOTRAIL_STATE_WRITTEN_OUTSIDE_OWNER_WARNING"))
        assertEquals("KOTRAIL_IMPLICIT_RECEIVER_AMBIGUOUS", DiagnosticIds.renamedTo("KOTRAIL_IMPLICIT_RECEIVER_FROM_OUTER_SCOPE"))
    }

    @Test
    fun `a suffix the new diagnostic has no factory for is dropped`() {
        assertEquals("KOTRAIL_MUTATED_OUTSIDE_OWNER", DiagnosticIds.renamedTo("KOTRAIL_STATE_WRITTEN_OUTSIDE_OWNER_ERROR"))
    }

    @Test
    fun `an id that was not renamed has no new name`() {
        assertNull(DiagnosticIds.renamedTo("KOTRAIL_MUTATED_OUTSIDE_OWNER"))
        assertNull(DiagnosticIds.renamedTo("KOTRAIL_NO_SUCH_CHECK"))
        assertNull(DiagnosticIds.renamedTo("UNCHECKED_CAST"))
    }

    @Test
    fun `a suppression names a diagnostic by any of its names, or by an id renamed to one`() {
        val names = listOf("KOTRAIL_MUTATED_OUTSIDE_OWNER", "KOTRAIL_MUTATED_OUTSIDE_OWNER_WARNING")
        assertTrue(DiagnosticIds.suppresses(setOf("KOTRAIL_MUTATED_OUTSIDE_OWNER"), names))
        assertTrue(DiagnosticIds.suppresses(setOf("DEPRECATION", "KOTRAIL_MUTATED_OUTSIDE_OWNER_WARNING"), names))
        assertTrue(DiagnosticIds.suppresses(setOf("KOTRAIL_STATE_WRITTEN_OUTSIDE_OWNER"), names))
        assertTrue(DiagnosticIds.suppresses(setOf("KOTRAIL_STATE_WRITTEN_OUTSIDE_OWNER_WARNING"), names))
        assertFalse(DiagnosticIds.suppresses(setOf("KOTRAIL_STATE_WRITTEN_OUTSIDE_OWNER_WARNING"), listOf("KOTRAIL_MUTATED_OUTSIDE_OWNER")))
        assertFalse(DiagnosticIds.suppresses(setOf("KOTRAIL_IMPLICIT_RECEIVER_FROM_OUTER_SCOPE", "KOTRAIL_FIRE_AND_FORGET_LAUNCH"), names))
    }

    @Test
    fun `a misspelled id is close to the id it meant`() {
        assertEquals(listOf("KOTRAIL_MUTATED_OUTSIDE_OWNER"), DiagnosticIds.closeTo("KOTRAIL_MUTATED_OUTSIDE_OWNR"))
        assertEquals(listOf("KOTRAIL_FILE_TOO_LONG"), DiagnosticIds.closeTo("KOTRAIL_FILE_TOO_LOGN"))
        assertEquals(listOf("KOTRAIL_NOT_NULL_ASSERTION"), DiagnosticIds.closeTo("KOTRAIL_NO_NOT_NULL_ASSERTION"))
        assertEquals(listOf("KOTRAIL_PREFER_VAL_WARNING"), DiagnosticIds.closeTo("KOTRAIL_PREFER_VAL_WARNIGN"))
    }

    @Test
    fun `an id halfway between two is close to both, and one far from every id to none`() {
        assertEquals(listOf("KOTRAIL_FILE_TOO_FLAT", "KOTRAIL_FILE_TOO_LONG"), DiagnosticIds.closeTo("KOTRAIL_FILE_TOO_LOT"))
        assertEquals(emptyList<String>(), DiagnosticIds.closeTo("KOTRAIL_NO_SUCH_CHECK"))
    }

    @Test
    fun `a short id allows fewer edits`() {
        assertEquals(listOf("KOTRAIL_PREFER_VAL"), DiagnosticIds.closeTo("KOTRAIL_PREFER_VA"))
        assertEquals(emptyList<String>(), DiagnosticIds.closeTo("KOTRAIL_PREFER_V"))
    }
}
