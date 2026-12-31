package com.markas.app

import com.markas.app.ui.WarmSlots
import org.junit.Assert.assertEquals
import org.junit.Test

class WarmSlotsTest {
    private val ids = listOf("a", "b", "c", "d")
    private val none = emptyList<String>()

    @Test fun unlimitedDropsNothing() {
        assertEquals(none, WarmSlots.pick(ids, 0) { false })
    }
    @Test fun withinLimitDropsNothing() {
        assertEquals(none, WarmSlots.pick(ids, 5) { false })
        assertEquals(none, WarmSlots.pick(ids, 4) { false })
    }
    @Test fun oldestGoFirst() {
        assertEquals(listOf("a", "b"), WarmSlots.pick(ids, 2) { false })
    }
    @Test fun keptOnesAreSkipped() {
        assertEquals(listOf("b", "c"), WarmSlots.pick(ids, 2) { it == "a" })
    }
    @Test fun allKeptStaysOverLimit() {
        assertEquals(none, WarmSlots.pick(ids, 1) { true })
    }
}
