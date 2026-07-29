package dev.vgrente.outbox.consumer

import dev.vgrente.outbox.shared.OrderEvent
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.kafka.support.Acknowledgment
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

@ExtendWith(MockitoExtension::class)
class EventConsumerTest {

    @Mock private lateinit var processingService: EventProcessingService
    @Mock private lateinit var acknowledgment: Acknowledgment

    private val consumer by lazy { EventConsumer(processingService) }

    @Test
    fun `acknowledges only after processing service returns`() {
        val event = anEvent()

        consumer.consume(event, acknowledgment)

        val ordered = inOrder(processingService, acknowledgment)
        ordered.verify(processingService).process(event)
        ordered.verify(acknowledgment).acknowledge()
    }

    @Test
    fun `does not acknowledge when processing service throws`() {
        val event = anEvent()
        doThrow(RuntimeException("db error")).`when`(processingService).process(event)

        assertThrows<RuntimeException> { consumer.consume(event, acknowledgment) }

        verify(acknowledgment, never()).acknowledge()
    }

    private fun anEvent() = OrderEvent(
        eventId = UUID.randomUUID(),
        orderId = UUID.randomUUID(),
        customerId = UUID.randomUUID(),
        amount = BigDecimal("49.99"),
        occurredAt = Instant.now(),
    )
}