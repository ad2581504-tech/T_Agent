package tr.tubitak.tagent.app

import org.junit.Assert.assertEquals
import org.junit.Test
import tr.tubitak.tagent.app.ui.home.DayPart
import tr.tubitak.tagent.app.ui.home.dayPartFor

class DayPartTest {
    @Test
    fun hourBoundaries() {
        assertEquals(DayPart.Night, dayPartFor(4))
        assertEquals(DayPart.Morning, dayPartFor(5))
        assertEquals(DayPart.Morning, dayPartFor(10))
        assertEquals(DayPart.Day, dayPartFor(11))
        assertEquals(DayPart.Evening, dayPartFor(17))
        assertEquals(DayPart.Evening, dayPartFor(21))
        assertEquals(DayPart.Night, dayPartFor(22))
        assertEquals(DayPart.Night, dayPartFor(0))
    }
}
