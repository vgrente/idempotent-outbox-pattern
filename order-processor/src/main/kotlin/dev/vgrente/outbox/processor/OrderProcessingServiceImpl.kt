package dev.vgrente.outbox.processor

import dev.vgrente.outbox.shared.Order
import dev.vgrente.outbox.shared.OrderEvent
import io.micrometer.core.instrument.Counter
import io.micrometer.core.instrument.MeterRegistry
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

@Service
@Transactional
class OrderProcessingServiceImpl(
    private val repository: OrderRepository,
    registry: MeterRegistry,
) : OrderProcessingService {

    private val duplicatesCounter = Counter.builder("poc.consumer.duplicates.skipped")
        .tag("consumer", "order-processor")
        .description("Duplicate orders absorbed by the idempotent insert")
        .register(registry)

    override fun process(order: Order) {
        val isNew = repository.insertIfAbsent(order)
        if (!isNew) {
            duplicatesCounter.increment()
            log.debug("Duplicate order {}, skipping outbox write", order.orderId)
            return
        }
        repository.insertOutboxEvent(
            OrderEvent(
                eventId = UUID.randomUUID(),
                orderId = order.orderId,
                customerId = order.customerId,
                amount = order.amount,
                occurredAt = Instant.now(),
            )
        )
        log.debug("Processed new order {}", order.orderId)
    }

    companion object {
        private val log = LoggerFactory.getLogger(OrderProcessingServiceImpl::class.java)
    }
}
