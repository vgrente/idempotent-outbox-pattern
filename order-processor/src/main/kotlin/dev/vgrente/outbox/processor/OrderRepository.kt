package dev.vgrente.outbox.processor

import tools.jackson.databind.ObjectMapper
import dev.vgrente.outbox.shared.Order
import dev.vgrente.outbox.shared.OrderEvent
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
class OrderRepository(
    private val jdbcClient: JdbcClient,
    private val objectMapper: ObjectMapper,
) {

    fun insertIfAbsent(order: Order): Boolean =
        jdbcClient.sql(
            """
            INSERT INTO orders (order_id, customer_id, amount, description)
            VALUES (:orderId, :customerId, :amount, :description)
            ON CONFLICT (order_id) DO NOTHING
            RETURNING order_id
            """.trimIndent()
        )
            .param("orderId", order.orderId)
            .param("customerId", order.customerId)
            .param("amount", order.amount)
            .param("description", order.description)
            .query(UUID::class.java)
            .optional()
            .isPresent

    fun countPending(): Double =
        jdbcClient.sql("SELECT COUNT(*) FROM outbox_events WHERE published = false")
            .query(Long::class.java)
            .single()
            .toDouble()

    fun findUnpublished(limit: Int): List<OrderEvent> =
        jdbcClient.sql(
            """
            SELECT payload FROM outbox_events
            WHERE published = false
            ORDER BY created_at
            LIMIT :limit
            """.trimIndent()
        )
            .param("limit", limit)
            .query(String::class.java)
            .list()
            .map { json -> objectMapper.readValue(json, OrderEvent::class.java) }

    fun markPublished(eventId: UUID) {
        jdbcClient.sql(
            "UPDATE outbox_events SET published = true, published_at = now() WHERE event_id = :eventId"
        )
            .param("eventId", eventId)
            .update()
    }

    fun insertOutboxEvent(event: OrderEvent) {
        jdbcClient.sql(
            """
            INSERT INTO outbox_events (event_id, order_id, payload)
            VALUES (:eventId, :orderId, CAST(:payload AS jsonb))
            """.trimIndent()
        )
            .param("eventId", event.eventId)
            .param("orderId", event.orderId)
            .param("payload", objectMapper.writeValueAsString(event))
            .update()
    }
}