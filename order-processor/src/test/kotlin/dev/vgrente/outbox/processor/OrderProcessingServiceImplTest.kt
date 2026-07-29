package dev.vgrente.outbox.processor

import dev.vgrente.outbox.shared.Order
import dev.vgrente.outbox.shared.OrderEvent
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.Mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoMoreInteractions
import org.mockito.junit.jupiter.MockitoExtension
import org.mockito.kotlin.argumentCaptor
import java.math.BigDecimal
import java.util.UUID

@ExtendWith(MockitoExtension::class)
class OrderProcessingServiceImplTest {

    @Mock private lateinit var repository: OrderRepository

    private val registry = SimpleMeterRegistry()
    private val service by lazy { OrderProcessingServiceImpl(repository, registry) }

    @Test
    fun `writes outbox event with correct order data when order is new`() {
        val order = anOrder()
        given(repository.insertIfAbsent(order)).willReturn(true)

        service.process(order)

        val captor = argumentCaptor<OrderEvent>()
        verify(repository).insertOutboxEvent(captor.capture())
        with(captor.firstValue) {
            assertThat(orderId).isEqualTo(order.orderId)
            assertThat(customerId).isEqualTo(order.customerId)
            assertThat(amount).isEqualTo(order.amount)
            assertThat(eventId).isNotNull()
            assertThat(occurredAt).isNotNull()
        }
    }

    @Test
    fun `skips outbox write when order is a duplicate`() {
        val order = anOrder()
        given(repository.insertIfAbsent(order)).willReturn(false)

        service.process(order)

        verify(repository).insertIfAbsent(order)
        verifyNoMoreInteractions(repository)
    }

    @Test
    fun `increments duplicates-skipped counter with order-processor tag on duplicate`() {
        val order = anOrder()
        given(repository.insertIfAbsent(order)).willReturn(false)

        service.process(order)

        assertThat(
            registry.counter("poc.consumer.duplicates.skipped", "consumer", "order-processor").count()
        ).isEqualTo(1.0)
    }

    private fun anOrder() = Order(
        orderId = UUID.randomUUID(),
        customerId = UUID.randomUUID(),
        amount = BigDecimal("99.99"),
        description = "test order",
    )
}