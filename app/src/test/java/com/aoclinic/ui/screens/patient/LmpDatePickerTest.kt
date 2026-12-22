package com.aoclinic.ui.screens.patient

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.*
import org.junit.Test

class LmpDatePickerTest {

    @Test
    fun testLocalMidnightMillis() {
        val cairoTz = TimeZone.getTimeZone("Africa/Cairo")
        val nyTz = TimeZone.getTimeZone("America/New_York")

        listOf(cairoTz, nyTz).forEach { tz ->
            val millis = localMidnightMillis(2026, 0, 15, tz)
            val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).apply {
                timeZone = tz
            }
            val formatted = sdf.format(Date(millis))
            assertEquals("15/01/2026", formatted)

            val cal = Calendar.getInstance(tz).apply {
                timeInMillis = millis
            }
            assertEquals(0, cal.get(Calendar.HOUR_OF_DAY))
            assertEquals(0, cal.get(Calendar.MINUTE))
            assertEquals(0, cal.get(Calendar.SECOND))
            assertEquals(0, cal.get(Calendar.MILLISECOND))
        }

        val cairoMillis = localMidnightMillis(2026, 0, 15, cairoTz)
        val nyMillis = localMidnightMillis(2026, 0, 15, nyTz)
        assertNotEquals(cairoMillis, nyMillis)
    }
}
