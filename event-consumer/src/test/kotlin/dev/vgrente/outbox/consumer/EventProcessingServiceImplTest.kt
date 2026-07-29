package dev.vgrente.outbox.consumer

import dev.vgrente.outbox.shared.OrderEvent
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatNoException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.Mock
import org.mockito.Mockito.verify
import org.mockito.junit.jupiter.MockitoExtension
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

@ExtendWith(MockitoExtension::class)
class EventProcessingServiceImplTest {

    @Mock private lateinit var repository: EventRepository

    private val registry = SimpleMeterRegistry()
    private val service by lazy { EventProcessingServiceImpl(repository, registry) }

    @Test
    fun `records event id when event is new`() {
        val event = anEvent()
        given(repository.insertIfAbsent(event.eventId)).willReturn(true)

        service.process(event)

        verify(repository).insertIfAbsent(event.eventId)
    }

    @Test
    fun `completes without exception when event is a duplicate`() {
        val event = anEvent()
        given(repository.insertIfAbsent(event.eventId)).willReturn(false)

        assertThatNoException().isThrownBy { service.process(event) }
    }

    @Test
    fun `increments duplicates-skipped counter with event-consumer tag on duplicate`() {
        val event = anEvent()
        given(repository.insertIfAbsent(event.eventId)).willReturn(false)

        service.process(event)

        assertThat(
            registry.counter("poc.consumer.duplicates.skipped", "consumer", "event-consumer").count()
        ).isEqualTo(1.0)
    }

    private fun anEvent() = OrderEvent(
        eventId = UUID.randomUUID(),
        orderId = UUID.randomUUID(),
        customerId = UUID.randomUUID(),
        amount = BigDecimal("49.99"),
        occurredAt = Instant.now(),
    )
}