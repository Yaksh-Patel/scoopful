package com.yaksh.thali.goal

import org.junit.Assert.assertEquals
import org.junit.Test

class GoalTest {

    @Test fun `fibre suggestion is 14 g per 1,000 kcal of the target`() {
        assertEquals(28, Goal.fibre(2000))
        assertEquals(22, Goal.fibre(1600))   // 22.4
        assertEquals(Goal.fibre(2000) in Goal.FIBRE.range, true)
    }

    @Test fun `a limit reads as one`() {
        assertEquals("under 300 mg cholesterol", Goal.CHOLESTEROL.describe(300))
        assertEquals("30 g fibre", Goal.FIBRE.describe(30))
        assertEquals("90 g protein", Goal.PROTEIN.describe(90))
    }

    @Test fun `protein keeps its stored key, so a set goal survives the update`() {
        assertEquals("protein_history", Goal.PROTEIN.prefsKey)
    }
}
