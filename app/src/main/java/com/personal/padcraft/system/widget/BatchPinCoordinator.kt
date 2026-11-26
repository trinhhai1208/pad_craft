package com.personal.padcraft.system.widget

import androidx.annotation.MainThread
import com.personal.padcraft.data.model.CustomIconConfig
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class PinResult(
    val token: String,
    val appWidgetId: Int
)

data class BatchPinState(
    val isRunning: Boolean = false,
    val currentIndex: Int = 0,
    val total: Int = 0,
    val currentLabel: String = "",
    val completedCount: Int = 0,
    val cancelledCount: Int = 0
)

interface PinRequestLauncher {
    fun currentIconWidgetIds(): Set<Int>
    fun requestPinIcon(config: CustomIconConfig, token: String): Boolean
}

/**
 * All mutating entry points are `@Synchronized` and, in production, always invoked on the main
 * thread (see [BatchPinCoordinator]) because `requestPinAppWidget` must be called from the UI.
 *
 * Sequential queue coordinator for pinning N 1x1 icons one by one without HyperOS
 * dropping simultaneous popups. Each queued item has a unique `token` and advances
 * at most once even if both `PinSuccessReceiver` and `ON_RESUME` diff fire.
 */
class BatchPinQueueEngine {
    private val queue = ArrayDeque<CustomIconConfig>()
    private var activeItem: CustomIconConfig? = null
    private var activeToken: String? = null
    private var beforeIds: Set<Int> = emptySet()
    private val advancedTokens = HashSet<String>()

    private val _state = MutableStateFlow(BatchPinState())
    val state: StateFlow<BatchPinState> = _state.asStateFlow()

    private val _results = MutableSharedFlow<PinResult>(extraBufferCapacity = 16)
    val results: SharedFlow<PinResult> = _results.asSharedFlow()

    @Synchronized
    fun start(items: List<CustomIconConfig>, launcher: PinRequestLauncher) {
        queue.clear()
        queue.addAll(items)
        advancedTokens.clear()
        activeItem = null
        activeToken = null
        _state.value = BatchPinState(
            isRunning = items.isNotEmpty(),
            currentIndex = 0,
            total = items.size
        )
        advanceNext(launcher)
    }

    @Synchronized
    fun onPinCallbackReceived(token: String, appWidgetId: Int, launcher: PinRequestLauncher) {
        _results.tryEmit(PinResult(token, appWidgetId))
        if (token != activeToken) return
        if (!advancedTokens.add(token)) return
        val s = _state.value
        _state.value = s.copy(completedCount = s.completedCount + 1)
        advanceNext(launcher)
    }

    /** Token of the item whose pin popup is currently shown (null when idle). */
    @Synchronized
    fun currentToken(): String? = activeToken

    /**
     * Called ~1.5 s after Studio `ON_RESUME` if the callback hasn't arrived yet.
     * [expectedToken] is the token that was active WHEN the activity resumed: if the queue has
     * moved on since (the callback arrived and the next popup is already open), the delayed
     * check must not judge the new item, so it returns null without doing anything.
     * Returns `(matchedIconConfig, newWidgetId)` if HyperOS pinned the widget silently.
     */
    @Synchronized
    fun onResumeFallback(expectedToken: String, launcher: PinRequestLauncher): Pair<CustomIconConfig, Int>? {
        val token = activeToken ?: return null
        if (token != expectedToken) return null
        val item = activeItem ?: return null
        if (!advancedTokens.add(token)) return null

        val afterIds = launcher.currentIconWidgetIds()
        val newIds = afterIds - beforeIds
        return if (newIds.size == 1) {
            val newId = newIds.first()
            val s = _state.value
            _state.value = s.copy(completedCount = s.completedCount + 1)
            advanceNext(launcher)
            item to newId
        } else {
            val s = _state.value
            _state.value = s.copy(cancelledCount = s.cancelledCount + 1)
            advanceNext(launcher)
            null
        }
    }

    @Synchronized
    fun cancelAll() {
        queue.clear()
        activeItem = null
        activeToken = null
        _state.value = _state.value.copy(isRunning = false)
    }

    private fun advanceNext(launcher: PinRequestLauncher) {
        val next = queue.removeFirstOrNull()
        if (next == null) {
            activeItem = null
            activeToken = null
            _state.value = _state.value.copy(isRunning = false)
            return
        }
        val token = UUID.randomUUID().toString()
        activeItem = next
        activeToken = token
        beforeIds = launcher.currentIconWidgetIds()

        val s = _state.value
        _state.value = s.copy(
            isRunning = true,
            currentIndex = s.currentIndex + 1,
            currentLabel = next.displayLabel
        )
        val launched = launcher.requestPinIcon(next, token)
        if (!launched && advancedTokens.add(token)) {
            _state.value = _state.value.copy(cancelledCount = _state.value.cancelledCount + 1)
            advanceNext(launcher)
        }
    }
}

object BatchPinCoordinator {
    val engine = BatchPinQueueEngine()

    @Volatile
    private var currentLauncher: PinRequestLauncher? = null

    fun attachLauncher(launcher: PinRequestLauncher) {
        currentLauncher = launcher
    }

    /** Must be called on the main thread (the next `requestPinAppWidget` is issued from here). */
    @MainThread
    fun start(items: List<CustomIconConfig>, launcher: PinRequestLauncher) {
        currentLauncher = launcher
        engine.start(items, launcher)
    }

    /** Must be called on the main thread; [PinSuccessReceiver] switches to `Dispatchers.Main` first. */
    @MainThread
    fun notifyPinSuccess(token: String, appWidgetId: Int) {
        val launcher = currentLauncher ?: return
        engine.onPinCallbackReceived(token, appWidgetId, launcher)
    }
}
