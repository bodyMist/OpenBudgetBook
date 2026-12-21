package com.bodymist.openbudgetbook.feature.settings.security

import org.junit.Assert.*
import org.junit.Test

class PinHasherTest {
    @Test fun deterministicSha256() {
        val expected = "03ac674216f3e15c761ee1a5e255f067953623c8b388b4459e13f978d7c846f4"
        assertEquals(expected, PinHasher.hash("1234"))
        assertTrue(PinHasher.verify("1234", expected))
        assertFalse(PinHasher.verify("1235", expected))
    }

    @Test fun storedHashesAreSaltedAndPreserveLeadingZeroes() {
        val saved = PinHasher.create("012345")
        assertNotEquals(saved, PinHasher.create("012345"))
        assertTrue(PinHasher.verify("012345", saved))
        assertFalse(PinHasher.verify("12345", saved))
        assertFalse(PinHasher.verify("012345", "v1:invalid"))
        assertFalse(PinHasher.verify("012345", ""))
    }
}
