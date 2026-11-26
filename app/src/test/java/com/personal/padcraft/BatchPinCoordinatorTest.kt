package com.personal.padcraft

import com.personal.padcraft.data.model.CustomIconConfig
import com.personal.padcraft.system.widget.BatchPinQueueEngine
import com.personal.padcraft.system.widget.PinRequestLauncher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchPinCoordinatorTest {

    private class FakeLauncher : PinRequestLauncher {
        var ids: Set<Int> = setOf(1, 2)
        val requested = mutableListOf<Pair<String, String>>()

        override fun currentIconWidgetIds(): Set<Int> = ids

        override fun requestPinIcon(config: CustomIconConfig, token: String): Boolean {
            requested.add(config.iconId to token)
            return true
        }
    }

    private fun icon(id: String) = CustomIconConfig(
        iconId = id,
        targetPackage = "com.example.$id",
        displayLabel = id
    )

    @Test
    fun advancesSequentiallyOncePerTokenEvenWithLateCallback() {
        val engine = BatchPinQueueEngine()
        val launcher = FakeLauncher()
        engine.start(listOf(icon("a"), icon("b"), icon("c")), launcher)

        assertEquals(1, launcher.requested.size)
        val tokenA = launcher.requested[0].second

        // Callback arrives for A -> advances to B
        engine.onPinCallbackReceived(tokenA, 10, launcher)
        assertEquals(2, launcher.requested.size)
        assertEquals("b", launcher.requested[1].first)

        // Late ON_RESUME or duplicate callback for A must NOT advance past B
        engine.onPinCallbackReceived(tokenA, 10, launcher)
        assertEquals(2, launcher.requested.size)

        // HyperOS swallows callback for B, but adds ID 11
        launcher.ids = setOf(1, 2, 11)
        val matched = engine.onResumeFallback(engine.currentToken()!!, launcher)
        assertNotNull(matched)
        assertEquals("b" to 11, matched!!.first.iconId to matched.second)
        assertEquals(3, launcher.requested.size)
        assertEquals("c", launcher.requested[2].first)

        // User cancels C -> no new ID added -> queue finishes cleanly
        val cancelled = engine.onResumeFallback(engine.currentToken()!!, launcher)
        assertNull(cancelled)
        assertFalse(engine.state.value.isRunning)
        assertEquals(2, engine.state.value.completedCount)
        assertEquals(1, engine.state.value.cancelledCount)
    }

    @Test
    fun callbackBeforeOnResumeAdvancesOnceAndResumeIsNoOp() {
        val engine = BatchPinQueueEngine()
        val launcher = FakeLauncher()
        engine.start(listOf(icon("a"), icon("b")), launcher)
        val tokenA = engine.currentToken()!!

        launcher.ids = setOf(1, 2, 10)
        engine.onPinCallbackReceived(tokenA, 10, launcher)
        assertEquals(2, launcher.requested.size)

        // The resume that followed A's popup must not re-bind A nor judge B.
        assertNull(engine.onResumeFallback(tokenA, launcher))
        assertEquals(2, launcher.requested.size)
        assertTrue(engine.state.value.isRunning)

        // User cancels B: B's own resume finds no new id -> queue ends cleanly.
        assertNull(engine.onResumeFallback(engine.currentToken()!!, launcher))
        assertFalse(engine.state.value.isRunning)
        assertEquals(1, engine.state.value.completedCount)
        assertEquals(1, engine.state.value.cancelledCount)
    }

    @Test
    fun lateCallbackAfterOnResumeNeverAdvancesAgain() {
        val engine = BatchPinQueueEngine()
        val launcher = FakeLauncher()
        engine.start(listOf(icon("a"), icon("b"), icon("c")), launcher)
        val tokenA = launcher.requested[0].second

        // Swallowed callback -> resume diff binds A and advances to B
        launcher.ids = setOf(1, 2, 10)
        val bound = engine.onResumeFallback(engine.currentToken()!!, launcher)
        assertEquals("a" to 10, bound!!.first.iconId to bound.second)
        assertEquals(2, launcher.requested.size)

        // The callback for A finally arrives: it is reported but must not skip B
        engine.onPinCallbackReceived(tokenA, 10, launcher)
        assertEquals(2, launcher.requested.size)
        assertEquals("b", launcher.requested.last().first)
    }

    @Test
    fun cancellingMiddleItemKeepsQueueGoing() {
        val engine = BatchPinQueueEngine()
        val launcher = FakeLauncher()
        engine.start(listOf(icon("a"), icon("b"), icon("c")), launcher)
        // The launcher has already added A's widget when its callback arrives.
        launcher.ids = setOf(1, 2, 10)
        engine.onPinCallbackReceived(launcher.requested[0].second, 10, launcher)

        // User cancels B (no new id)
        assertNull(engine.onResumeFallback(engine.currentToken()!!, launcher))
        assertEquals("c", launcher.requested.last().first)

        engine.onPinCallbackReceived(launcher.requested.last().second, 12, launcher)
        assertFalse(engine.state.value.isRunning)
        assertEquals(2, engine.state.value.completedCount)
        assertEquals(1, engine.state.value.cancelledCount)
        assertEquals(listOf("a", "b", "c"), launcher.requested.map { it.first })
    }

    @Test
    fun ambiguousDiffDoesNotBindAnything() {
        val engine = BatchPinQueueEngine()
        val launcher = FakeLauncher()
        engine.start(listOf(icon("a")), launcher)
        // Two unknown ids appeared (e.g. user also added a widget manually): never guess.
        launcher.ids = setOf(1, 2, 10, 11)
        assertNull(engine.onResumeFallback(engine.currentToken()!!, launcher))
        assertEquals(1, engine.state.value.cancelledCount)
    }

    @Test
    fun failedLaunchSkipsToNextItem() {
        val engine = BatchPinQueueEngine()
        val launcher = object : PinRequestLauncher {
            val requested = mutableListOf<String>()
            override fun currentIconWidgetIds(): Set<Int> = emptySet()
            override fun requestPinIcon(config: CustomIconConfig, token: String): Boolean {
                requested.add(config.iconId)
                return config.iconId != "a"
            }
        }
        engine.start(listOf(icon("a"), icon("b")), launcher)
        assertEquals(listOf("a", "b"), launcher.requested)
        assertEquals(1, engine.state.value.cancelledCount)
        assertTrue(engine.state.value.isRunning)
    }

    @Test
    fun staleResumeTimerDoesNotCancelTheNextItem() {
        val engine = BatchPinQueueEngine()
        val launcher = FakeLauncher()
        engine.start(listOf(icon("a"), icon("b"), icon("c")), launcher)

        // A's popup closes -> ON_RESUME captures token A, timer starts.
        val tokenAtResume = engine.currentToken()!!
        // A's callback arrives first and opens B's popup.
        launcher.ids = setOf(1, 2, 10)
        engine.onPinCallbackReceived(tokenAtResume, 10, launcher)
        assertEquals("b", launcher.requested.last().first)

        // The 1.5 s timer from A's resume fires while B's popup is still open: no-op.
        assertNull(engine.onResumeFallback(tokenAtResume, launcher))
        assertEquals(2, launcher.requested.size)
        assertEquals(0, engine.state.value.cancelledCount)
        assertTrue(engine.state.value.isRunning)
    }
}
