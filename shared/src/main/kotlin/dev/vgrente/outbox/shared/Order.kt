package dev.vgrente.outbox.shared

import java.math.BigDecimal
import java.util.UUID

data class Order(
    val orderId: UUID,
    val customerId: UUID,
    val amount: BigDecimal,
    val description: String,
)