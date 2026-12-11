package com.example.parser

import com.example.data.model.DetectedNotificationEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object AutoTransactionBus {
    private val _pendingEvents = MutableStateFlow<List<DetectedNotificationEvent>>(emptyList())
    val pendingEvents: StateFlow<List<DetectedNotificationEvent>> = _pendingEvents.asStateFlow()

    fun enqueue(event: DetectedNotificationEvent) {
        _pendingEvents.update { current ->
            if (current.any { it.eventId == event.eventId }) current
            else (listOf(event) + current).take(20)
        }
    }

    fun dismiss(eventId: String) {
        _pendingEvents.update { list -> list.filterNot { it.eventId == eventId } }
    }

    fun clearAll() {
        _pendingEvents.value = emptyList()
    }
}
