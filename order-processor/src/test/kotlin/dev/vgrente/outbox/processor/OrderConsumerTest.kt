package dev.vgrente.outbox.processor

import dev.vgrente.outbox.shared.Order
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
import java.util.UUID

@ExtendWith(MockitoExtension::class)
class OrderConsumerTest {

    @Mock private lateinit var processingService: OrderProcessingService
    @Mock private lateinit var acknowledgment: Acknowledgment

    private val consumer by lazy { OrderConsumer(processingService) }

    @Test
    fun `acknowledges only after processing service returns`() {
        val order = anOrder()

        consumer.consume(order, acknowledgment)

        val ordered = inOrder(processingService, acknowledgment)
        ordered.verify(processingService).process(order)
        ordered.verify(acknowledgment).acknowledge()
    }

    @Test
    fun `does not acknowledge when processing service throws`() {
        val order = anOrder()
        doThrow(RuntimeException("db error")).`when`(processingService).process(order)

        assertThrows<RuntimeException> { consumer.consume(order, acknowledgment) }

        verify(acknowledgment, never()).acknowledge()
    }

    private fun anOrder() = Order(
        orderId = UUID.randomUUID(),
        customerId = UUID.randomUUID(),
        amount = BigDecimal("99.99"),
        description = "test order",
    )
}