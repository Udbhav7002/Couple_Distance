package com.closer.app

import com.closer.app.data.MemberProfile
import com.closer.app.data.firstInitial
import org.junit.Assert.assertEquals
import org.junit.Test

class ModelsTest {

    @Test
    fun `firstInitial trims and uppercases ascii names`() {
        assertEquals("U", "  udbhav".firstInitial())
        assertEquals("U", MemberProfile("uid", " Udbhav", 0).initial)
    }

    @Test
    fun `firstInitial keeps supplementary Unicode surrogate pairs intact`() {
        // U+20000 (CJK Extension B), outside the BMP and encoded as a surrogate pair.
        assertEquals("𠀀", "𠀀 Alex".firstInitial())
        assertEquals("É", "élan".firstInitial())
    }

    @Test
    fun `firstInitial falls back to question mark for blank names`() {
        assertEquals("?", "".firstInitial())
        assertEquals("?", "   ".firstInitial())
    }
}
