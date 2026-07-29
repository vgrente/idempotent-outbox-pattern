package dev.vgrente.outbox.consumer

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
class EventRepository(private val jdbcClient: JdbcClient) {

    fun insertIfAbsent(eventId: UUID): Boolean =
        jdbcClient.sql(
            """
            INSERT INTO processed_events (event_id)
            VALUES (:eventId)
            ON CONFLICT (event_id) DO NOTHING
            RETURNING event_id
            """.trimIndent()
        )
            .param("eventId", eventId)
            .query(UUID::class.java)
            .optional()
            .isPresent
}
