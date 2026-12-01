package com.aoclinic.financial

import com.aoclinic.domain.Piastres
import org.junit.Assert.assertEquals
import org.junit.Test

class PiastresTest {

    @Test
    fun testResolveAndFromPounds() {
        assertEquals(0L, Piastres.resolve(0.0, 0))
        assertEquals(5000L, Piastres.resolve(50.0, 0))
        assertEquals(7777L, Piastres.resolve(50.0, 7777))
        assertEquals(500L, Piastres.resolve(0.0, 500))
        assertEquals(-1050L, Piastres.resolve(-10.5, 0))
        assertEquals(30L, Piastres.resolve(0.30000000000000004, 0))
        assertEquals(1234L, Piastres.fromPounds(12.34))
        assertEquals(-50L, Piastres.fromPounds(-0.5))
    }
}
