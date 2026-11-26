package com.personal.padcraft.system.widget

import com.personal.padcraft.data.model.PlacedKind
import java.util.concurrent.ConcurrentHashMap

data class PendingPinRequest(
    val token: String,
    val kind: PlacedKind,
    val targetId: String,
    val beforeIds: Set<Int>,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Process-local store for pending `requestPinAppWidget` calls (15s TTL)
 * to recover if HyperOS Launcher pins the widget but swallows `PinSuccessReceiver`.
 */
object PendingPinStore {
    private const val TTL_MS = 15_000L
    private val pending = ConcurrentHashMap<String, PendingPinRequest>()

    fun register(request: PendingPinRequest) {
        pruneExpired()
        pending[request.token] = request
    }

    fun consume(token: String): PendingPinRequest? {
        pruneExpired()
        return pending.remove(token)
    }

    fun findMatchForNewId(kind: PlacedKind, newWidgetId: Int): PendingPinRequest? {
        pruneExpired()
        val match = pending.values
            .filter { it.kind == kind && newWidgetId !in it.beforeIds }
            .maxByOrNull { it.createdAt }
        if (match != null) {
            pending.remove(match.token)
        }
        return match
    }

    /** Returns the still-unresolved request for [token] (not yet bound by callback or onUpdate). */
    fun peek(token: String): PendingPinRequest? {
        pruneExpired()
        return pending[token]
    }

    /** Drops pending requests for [targetId] once it was bound by another path (e.g. ON_RESUME diff). */
    fun consumeTarget(kind: PlacedKind, targetId: String) {
        pending.entries.removeIf { it.value.kind == kind && it.value.targetId == targetId }
    }

    fun activeRequests(kind: PlacedKind): List<PendingPinRequest> {
        pruneExpired()
        return pending.values.filter { it.kind == kind }
    }

    private fun pruneExpired() {
        val now = System.currentTimeMillis()
        pending.entries.removeIf { now - it.value.createdAt > TTL_MS }
    }
}
