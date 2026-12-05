package dev.ustno.mind.assist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MindScreenShotTest {
    private fun shot(size: Int = 3): Shot = Shot(ByteArray(size), 10, 20, 85)

    @Test fun smallPictureIsNotEnlarged() {
        val size = mindShotSize(1000, 1500)
        assertEquals(1000, size.width)
        assertEquals(1500, size.height)
    }

    @Test fun longSideIsScaledDownAndKeepsTheRatio() {
        val size = mindShotSize(1248, 1972)
        assertEquals(992, size.width)
        assertEquals(1568, size.height)
        val wide = mindShotSize(3136, 1000)
        assertEquals(1568, wide.width)
        assertEquals(500, wide.height)
    }

    @Test fun sidesAreAtLeastOne() {
        val size = mindShotSize(0, 5000)
        assertEquals(1, size.width)
        assertEquals(1568, size.height)
    }

    @Test fun firstQualityThatFitsIsTaken() {
        val tried = mutableListOf<Int>()
        val picked = mindPickQuality({ quality ->
            tried.add(quality)
            ByteArray(if (quality > 60) 800 else 100)
        }, 500)
        assertEquals(55, picked?.quality)
        assertEquals(listOf(85, 70, 55), tried)
    }

    @Test fun nothingIsKeptWhenEvenTheLowestQualityIsTooBig() {
        assertNull(mindPickQuality({ ByteArray(900) }, 500))
    }

    @Test fun nothingIsKeptWhenTheEncoderFails() {
        var calls = 0
        assertNull(mindPickQuality({ calls++; null }, 500))
        assertEquals(1, calls)
    }

    @Test fun factsHaveNumbersOnly() {
        assertEquals("screenshot kept bytes=3 size=10x20 quality=85", shot().facts())
    }

    @Test fun aFreshPanelDropsTheOldPicture() {
        val store = MindShotStore()
        store.beginShow(wasVisible = false)
        store.put(shot())
        store.beginShow(wasVisible = false)
        assertNull(store.current())
        assertNull(store.forAsk())
    }

    @Test fun aSecondPressKeepsTheOldPictureOnlyForTheQuestion() {
        val store = MindShotStore()
        store.beginShow(wasVisible = false)
        val first = shot(1)
        store.put(first)
        store.beginShow(wasVisible = true)
        assertNull(store.current())
        assertSame(first, store.forAsk())
        val second = shot(2)
        store.put(second)
        assertSame(second, store.forAsk())
    }

    @Test fun clearForgetsBoth() {
        val store = MindShotStore()
        store.put(shot())
        store.beginShow(wasVisible = true)
        store.clear()
        assertNull(store.forAsk())
        assertTrue(store.current() == null)
    }
}
