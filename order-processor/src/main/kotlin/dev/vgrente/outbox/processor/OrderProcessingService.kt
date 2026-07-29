package dev.vgrente.outbox.processor

import dev.vgrente.outbox.shared.Order

interface OrderProcessingService {
    fun process(order: Order)
}