package com.personal.tunog.riding

import com.personal.tunog.ui.cameBack
import org.junit.Assert.*
import org.junit.Test

class SlideTest {
    @Test fun theSideFollowsTheQueue() {
        assertFalse(cameBack(3, 4, 10)); assertTrue(cameBack(4, 3, 10))
        assertFalse(cameBack(9, 0, 10)); assertTrue(cameBack(0, 9, 10)) // round the ends
        assertFalse(cameBack(0, 1, 2)); assertTrue(cameBack(1, 0, 2))
        assertFalse(cameBack(-1, 0, 5)); assertFalse(cameBack(2, 2, 5)) // another list
    }
}
