package dev.vgrente.outbox.processor

import dev.vgrente.outbox.shared.Order
import dev.vgrente.outbox.shared.OrderEvent
import org.assertj.core.api.Assertions.assertThat
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.utility.DockerImageName
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

@Testcontainers
class OrderRepositoryIntegrationTest {

    private val repository = OrderRepository(jdbcClient, jacksonObjectMapper())

    @BeforeEach
    fun cleanDatabase() {
        jdbcClient.sql("TRUNCATE TABLE outbox_events, orders").update()
    }

    @Test
    fun `insertIfAbsent returns true for a new order and false for a duplicate`() {
        val order = anOrder()

        val first = repository.insertIfAbsent(order)
        val second = repository.insertIfAbsent(order)

        assertThat(first).isTrue()
        assertThat(second).isFalse()
    }

    @Test
    fun `insertOutboxEvent round-trips the event through the jsonb payload`() {
        val order = anOrder()
        repository.insertIfAbsent(order)
        val event = anEvent(order.orderId)

        repository.insertOutboxEvent(event)

        assertThat(repository.findUnpublished(10)).containsExactly(event)
    }

    @Test
    fun `markPublished excludes the event from findUnpublished and countPending`() {
        val order = anOrder()
        repository.insertIfAbsent(order)
        val event = anEvent(order.orderId)
        repository.insertOutboxEvent(event)

        repository.markPublished(event.eventId)

        assertThat(repository.findUnpublished(10)).isEmpty()
        assertThat(repository.countPending()).isEqualTo(0.0)
    }

    @Test
    fun `countPending reflects unpublished outbox rows`() {
        val order = anOrder()
        repository.insertIfAbsent(order)
        repository.insertOutboxEvent(anEvent(order.orderId))
        repository.insertOutboxEvent(anEvent(order.orderId))

        assertThat(repository.countPending()).isEqualTo(2.0)
    }

    private fun anOrder() = Order(
        orderId = UUID.randomUUID(),
        customerId = UUID.randomUUID(),
        amount = BigDecimal("99.99"),
        description = "test order",
    )

    private fun anEvent(orderId: UUID) = OrderEvent(
        eventId = UUID.randomUUID(),
        orderId = orderId,
        customerId = UUID.randomUUID(),
        amount = BigDecimal("49.99"),
        occurredAt = Instant.now(),
    )

    companion object {
        @Container
        @JvmStatic
        private val postgres = PostgreSQLContainer(DockerImageName.parse("postgres:18.3-alpine"))

        private lateinit var jdbcClient: JdbcClient

        @BeforeAll
        @JvmStatic
        fun migrate() {
            val dataSource = DriverManagerDataSource(postgres.jdbcUrl, postgres.username, postgres.password)
            Flyway.configure().dataSource(dataSource).load().migrate()
            jdbcClient = JdbcClient.create(dataSource)
        }
    }
}
