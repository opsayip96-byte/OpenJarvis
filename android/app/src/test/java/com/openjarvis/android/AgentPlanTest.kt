package com.openjarvis.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AgentPlanTest {
    @Test
    fun parsesMultipleLocalActionsInOrder() {
        assertEquals(
            listOf("note add remember charger", "task add charge phone", "battery"),
            AgentPlan.parse("agent: note add remember charger then task add charge phone then battery")
        )
    }

    @Test
    fun rejectsMoreThanFourSteps() {
        assertEquals(emptyList<String>(), AgentPlan.parse("agent: time then date then battery then notes then tasks"))
    }

    @Test
    fun rejectsUnsupportedOrPotentiallyDangerousActions() {
        assertEquals(emptyList<String>(), AgentPlan.parse("agent: open settings then delete all files"))
        assertEquals(emptyList<String>(), AgentPlan.parse("agent: open termux"))
    }

    @Test
    fun rejectsEmptyNotesAndTasks() {
        assertEquals(emptyList<String>(), AgentPlan.parse("agent: note add "))
        assertEquals(emptyList<String>(), AgentPlan.parse("agent: task add "))
    }

    @Test
    fun leavesNormalMessagesForExistingCommandRouter() {
        assertNull(AgentPlan.parse("what time is it?"))
    }
}
