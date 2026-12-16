/*
 * This file is part of 白い熊 天気, a fork of Breezy Weather.
 *
 * It is free software: you can redistribute it and/or modify it under the terms of the GNU Lesser
 * General Public License as published by the Free Software Foundation, version 3 of the License.
 */

package org.breezyweather.tenki

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * shiroikuma fork: what a refresh asked for by hand is doing right now, step by step — for the
 * progress dialog the pull-down opens.
 *
 * Only a refresh that carries a [Tracker] in its coroutine context reports here, so the background
 * refreshes, widgets and the automation broadcast never show up in a dialog the reader did not ask
 * for. The tracker travels with the coroutine, into every source’s request.
 */
object TenkiRefreshProgress {

    enum class Status { WAITING, RUNNING, DONE, FRESH, FAILED, CANCELLED }

    data class Item(
        val key: String,
        val name: String,
        val detail: String?,
        val status: Status = Status.WAITING,
        val startedAt: Long? = null,
        val endedAt: Long? = null,
        /** A button under the step, for what the reader can do about it by hand. */
        val action: String? = null,
    )

    data class State(
        val place: String,
        val startedAt: Long,
        val items: List<Item>,
        val finished: Boolean = false,
        val cancelled: Boolean = false,
        /** The reader hid the dialog: the refresh runs on, the dialog stays away until the next one. */
        val hidden: Boolean = false,
    ) {
        val total get() = items.size
        val completed get() = items.count { it.status !in setOf(Status.WAITING, Status.RUNNING) }
        val failed get() = items.count { it.status == Status.FAILED }
    }

    private val _state = MutableStateFlow<State?>(null)
    val state: StateFlow<State?> = _state

    const val KEY_LOCATION = "location"
    const val KEY_ASSEMBLE = "assemble"

    /** The long-term averages: may outlast the forecast, and the dialog waits for them. */
    const val KEY_CLIMATE = "climate"

    /** Kachelmannwetter's row: its source id, where the by-hand button hangs. */
    const val KEY_KACHELMANN = "kachelmann"

    private val lingering = setOf(KEY_CLIMATE)

    @Volatile private var pendingFinish = false

    /** Marks the coroutine whose refresh is reported here. */
    class Tracker : AbstractCoroutineContextElement(Key) {
        companion object Key : CoroutineContext.Key<Tracker>
    }

    /** True when the running coroutine is the one being reported. */
    suspend fun isTracked() = currentCoroutineContext()[Tracker] != null

    fun begin(place: String, locationStep: String, assembleStep: String) {
        pendingFinish = false
        _state.value = State(
            place = place,
            startedAt = System.currentTimeMillis(),
            items = listOf(Item(KEY_LOCATION, locationStep, null), Item(KEY_ASSEMBLE, assembleStep, null))
        )
    }

    /** Adds the steps of one source, in front of the final assembling step. */
    fun add(key: String, name: String, detail: String?) = _state.update { s ->
        if (s == null || s.finished || s.items.any { it.key == key }) return@update s
        s.copy(items = s.items.dropLast(1) + Item(key, name, detail) + s.items.last())
    }

    /** Rewrites the second line of a step — how far a long download has got. */
    fun detail(key: String, text: String?) = _state.update { s ->
        if (s == null || s.finished) return@update s
        s.copy(items = s.items.map { if (it.key == key) it.copy(detail = text) else it })
    }

    /** Puts a button under a step, or takes it away. */
    fun action(key: String, label: String?) = _state.update { s ->
        if (s == null) return@update s
        s.copy(items = s.items.map { if (it.key == key) it.copy(action = label) else it })
    }

    fun set(key: String, status: Status) {
        setStatus(key, status)
        val s = _state.value
        if (pendingFinish && s != null && s.items.none { it.key in lingering && it.status == Status.RUNNING }) {
            finish(cancelled = false)
        }
    }

    private fun setStatus(key: String, status: Status) = _state.update { s ->
        if (s == null || s.finished) return@update s
        val now = System.currentTimeMillis()
        s.copy(
            items = s.items.map {
                if (it.key != key) {
                    it
                } else {
                    it.copy(
                        status = status,
                        startedAt = if (status == Status.RUNNING) now else it.startedAt ?: now,
                        endedAt = if (status == Status.RUNNING || status == Status.WAITING) null else now
                    )
                }
            }
        )
    }

    fun finish(cancelled: Boolean) {
        val s = _state.value
        // The forecast is in, but a step that may take longer is still going: end with it
        if (!cancelled && s != null && s.items.any { it.key in lingering && it.status == Status.RUNNING }) {
            pendingFinish = true
            return
        }
        pendingFinish = false
        end(cancelled)
    }

    private fun end(cancelled: Boolean) = _state.update { s ->
        if (s == null || s.finished) return@update s
        val now = System.currentTimeMillis()
        s.copy(
            finished = true,
            cancelled = cancelled,
            items = s.items.map {
                if (it.status == Status.WAITING || it.status == Status.RUNNING) {
                    it.copy(status = Status.CANCELLED, endedAt = now)
                } else {
                    it
                }
            }
        )
    }

    fun hide() = _state.update { it?.copy(hidden = true) }

    /** The dialog was closed after the end: nothing left to show. */
    fun clear() {
        if (_state.value?.finished == true) _state.value = null
    }
}
