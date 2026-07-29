package dev.vgrente.outbox.shared

import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

data class OrderEvent(
    val eventId: UUID,
    val orderId: UUID,
    val customerId: UUID,
    val amount: BigDecimal,
    val occurredAt: Instant,
)