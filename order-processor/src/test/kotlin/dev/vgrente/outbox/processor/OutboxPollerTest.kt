package dev.vgrente.outbox.processor

import dev.vgrente.outbox.shared.OrderEvent
import dev.vgrente.outbox.shared.Topics
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.Mock
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.junit.jupiter.MockitoExtension
import org.mockito.kotlin.any
import org.springframework.kafka.core.KafkaTemplate
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CompletableFuture

@ExtendWith(MockitoExtension::class)
class OutboxPollerTest {

    @Mock private lateinit var repository: OrderRepository
    @Mock private lateinit var kafkaTemplate: KafkaTemplate<String, OrderEvent>

    private val registry = SimpleMeterRegistry()

    @BeforeEach
    fun stubSend() {
        given(kafkaTemplate.send(any<String>(), any<String>(), any<OrderEvent>()))
            .willReturn(CompletableFuture.completedFuture(null))
    }

    @Test
    fun `requests events from repository using the configured batch size`() {
        given(repository.findUnpublished(any())).willReturn(listOf(anEvent()))

        pollerWith(failMarkProbability = 0.0, batchSize = 25).poll()

        verify(repository).findUnpublished(25)
    }

    @Test
    fun `publishes each unpublished event to order-events topic keyed by event id`() {
        val event = anEvent()
        given(repository.findUnpublished(any())).willReturn(listOf(event))

        pollerWith(failMarkProbability = 0.0).poll()

        verify(kafkaTemplate).send(Topics.ORDER_EVENTS, event.eventId.toString(), event)
    }

    @Test
    fun `marks event as published only after kafka send`() {
        val event = anEvent()
        given(repository.findUnpublished(any())).willReturn(listOf(event))

        pollerWith(failMarkProbability = 0.0).poll()

        val ordered = inOrder(kafkaTemplate, repository)
        ordered.verify(kafkaTemplate).send(any<String>(), any<String>(), any<OrderEvent>())
        ordered.verify(repository).markPublished(event.eventId)
    }

    @Test
    fun `skips mark-published when fail-mark-probability is 1`() {
        val event = anEvent()
        given(repository.findUnpublished(any())).willReturn(listOf(event))

        pollerWith(failMarkProbability = 1.0).poll()

        verify(kafkaTemplate).send(any<String>(), any<String>(), any<OrderEvent>())
        verify(repository, never()).markPublished(any())
    }

    @Test
    fun `does not mark published and continues to next event when send times out`() {
        val timedOut = anEvent()
        val delivered = anEvent()
        given(repository.findUnpublished(any())).willReturn(listOf(timedOut, delivered))
        given(kafkaTemplate.send(Topics.ORDER_EVENTS, timedOut.eventId.toString(), timedOut))
            .willReturn(CompletableFuture())

        pollerWith(failMarkProbability = 0.0, sendTimeout = Duration.ofMillis(50)).poll()

        verify(repository, never()).markPublished(timedOut.eventId)
        verify(repository).markPublished(delivered.eventId)
    }

    @Test
    fun `increments published counter when event is marked published`() {
        val event = anEvent()
        given(repository.findUnpublished(any())).willReturn(listOf(event))

        pollerWith(failMarkProbability = 0.0).poll()

        assertThat(registry.counter("poc.outbox.published").count()).isEqualTo(1.0)
    }

    @Test
    fun `does not increment published counter when chaos knob skips mark`() {
        val event = anEvent()
        given(repository.findUnpublished(any())).willReturn(listOf(event))

        pollerWith(failMarkProbability = 1.0).poll()

        assertThat(registry.counter("poc.outbox.published").count()).isEqualTo(0.0)
    }

    private fun pollerWith(
        failMarkProbability: Double,
        sendTimeout: Duration = Duration.ofSeconds(10),
        batchSize: Int = 100,
    ) = OutboxPoller(
        repository, kafkaTemplate,
        OutboxPollerProperties(intervalMs = 5000, failMarkProbability = failMarkProbability, batchSize = batchSize),
        registry,
        sendTimeout,
    )

    private fun anEvent() = OrderEvent(
        eventId = UUID.randomUUID(),
        orderId = UUID.randomUUID(),
        customerId = UUID.randomUUID(),
        amount = BigDecimal("49.99"),
        occurredAt = Instant.now(),
    )
}
