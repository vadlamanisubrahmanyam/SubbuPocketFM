package com.subbu.pocketwave.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Counts down and then asks the playback service to fade out and pause. */
class SleepTimer(private val scope: CoroutineScope) {
    private val _remainingMs = MutableStateFlow(0L)
    val remainingMs: StateFlow<Long> = _remainingMs

    /** Set by the playback service while it is running. */
    @Volatile var onExpire: (suspend () -> Unit)? = null
    private var job: Job? = null

    fun start(minutes: Int) {
        job?.cancel()
        val end = System.currentTimeMillis() + minutes * 60_000L
        job = scope.launch(Dispatchers.Main) {
            while (true) {
                val left = end - System.currentTimeMillis()
                if (left <= 0) break
                _remainingMs.value = left
                delay(1000)
            }
            _remainingMs.value = 0
            onExpire?.invoke()
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        _remainingMs.value = 0
    }
}
