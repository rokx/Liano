package com.rokx.liano

import org.junit.Assert.assertEquals
import org.junit.Test

class ButtonGridTest {
    @Test
    fun songColumnsIncludeTheGaps() {
        assertEquals(1, gridColumns(471f, 1f, false))
        assertEquals(2, gridColumns(472f, 1f, false))
        assertEquals(3, gridColumns(712f, 1f, false))
        assertEquals(3, gridColumns(1600f, 1f, false))
    }

    @Test
    fun largerTextReducesColumns() {
        assertEquals(2, gridColumns(800f, 1.5f, false))
        assertEquals(1, gridColumns(300f, 2f, true))
    }

    @Test
    fun sixActionsUseBalancedRows() {
        assertEquals(3, gridColumns(550f, 1f, true))
        assertEquals(3, gridColumns(711f, 1f, true))
        assertEquals(6, gridColumns(712f, 1f, true))
    }
}
