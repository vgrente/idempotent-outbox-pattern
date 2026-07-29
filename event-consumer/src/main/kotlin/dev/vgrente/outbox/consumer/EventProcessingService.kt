package dev.vgrente.outbox.consumer

import dev.vgrente.outbox.shared.OrderEvent

interface EventProcessingService {
    fun process(event: OrderEvent)
}