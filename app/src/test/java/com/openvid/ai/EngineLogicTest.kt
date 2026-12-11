package com.openvid.ai

import com.openvid.ai.core.*
import com.openvid.ai.engine.*
import com.openvid.ai.tools.CalculatorTool
import org.junit.Assert.*
import org.junit.Test

class EngineLogicTest {
    private fun play(block: (ActivityEventManager) -> Unit): AgentRequestState {
        var s: AgentRequestState? = null
        val bus = ActivityEventManager { e -> s = AgentReducer.reduce(s, e) }
        bus.requestStarted("r", "c"); block(bus)
        return s!!
    }

    @Test fun duplicateLifecycleEventsAreIgnored() {
        val s = play { b -> repeat(3) { b.created("r", "a", ActivityType.SEARCHING, "Search", running = true) } }
        assertEquals(1, s.activities.size)
    }

    @Test fun finishedActivityIsNeverRevived() {
        val s = play { b -> b.started("r", "a"); b.completed("r", "a")
            b.publish(AgentEvent("x1", "r", EventType.ACTIVITY_STARTED, 1L, "a", status = ActivityStatus.RUNNING)) }
        assertEquals(ActivityStatus.COMPLETED, s.activities.single().status)
    }

    @Test fun cancelKeepsCompletedAndCancelsRest() {
        val s = play { b -> b.plan("r", listOf(PlannedActivity("a", ActivityType.THINKING, "A"), PlannedActivity("b", ActivityType.THINKING, "B"), PlannedActivity("c", ActivityType.GENERATING_RESPONSE, "C")))
            b.started("r", "a"); b.completed("r", "a"); b.started("r", "b"); b.cancelled("r") }
        assertEquals(RequestPhase.CANCELLED, s.phase)
        assertEquals(listOf(ActivityStatus.COMPLETED, ActivityStatus.CANCELLED, ActivityStatus.CANCELLED), s.activities.map { it.status })
        assertNull(s.thinkingStatus)
    }

    @Test fun failedRequestMarksRunningFailedAndKeepsCompleted() {
        val err = AgentError(ErrorKind.TIMEOUT, "t", true)
        val s = play { b -> b.started("r", "a"); b.completed("r", "a"); b.started("r", "b"); b.requestFailed("r", err) }
        assertEquals(listOf(ActivityStatus.COMPLETED, ActivityStatus.FAILED), s.activities.map { it.status })
        assertEquals(err, s.error)
    }

    @Test fun progressOnlyWhenPlanKnown() {
        val noPlan = play { b -> b.started("r", "a"); b.completed("r", "a") }
        assertNull(SummaryManager.build(noPlan).progress)
        val plan = play { b -> b.plan("r", listOf(PlannedActivity("a", ActivityType.THINKING, "A"), PlannedActivity("b", ActivityType.THINKING, "B"))); b.started("r", "a"); b.completed("r", "a") }
        assertEquals(0.5f, SummaryManager.build(plan).progress!!, 0.001f)
        assertEquals(1, SummaryManager.build(plan).pending.size)
    }

    @Test fun thinkingStatusFollowsRunningActivity() {
        val s = play { b -> b.created("r", "s", ActivityType.SEARCHING, "Search", running = true) }
        assertEquals(ThinkingStatus.SEARCHING, s.thinkingStatus)
    }

    @Test fun responseChunksAccumulate() {
        val s = play { b -> b.chunk("r", "Hel"); b.chunk("r", "lo"); b.responseCompleted("r") }
        assertEquals("Hello", s.responseText); assertEquals(ThinkingStatus.COMPLETED, s.thinkingStatus)
    }

    @Test fun calculator() {
        assertEquals(833.333, CalculatorTool.evaluate("(12.5*4)^2/3"), 0.001)
        assertEquals(-4.0, CalculatorTool.evaluate("-2^2"), 0.0)
        assertEquals(10.0, CalculatorTool.evaluate("sqrt(16)+2*3"), 0.0)
        assertThrows(IllegalStateException::class.java) { CalculatorTool.evaluate("2+*") }
    }

    @Test fun contextStartsWithUserTurn() {
        val t = listOf(Turn(TurnRole.MODEL, listOf(Part.Text("x"))), Turn(TurnRole.USER, listOf(Part.Text("y"))))
        assertEquals(TurnRole.USER, ContextManager.trim(t).first().role)
    }
}
