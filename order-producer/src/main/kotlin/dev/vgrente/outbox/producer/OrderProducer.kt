package dev.vgrente.outbox.producer

import dev.vgrente.outbox.shared.Order
import dev.vgrente.outbox.shared.Topics
import org.slf4j.LoggerFactory
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID
import kotlin.random.Random

@Service
class OrderProducer(
    private val kafkaTemplate: KafkaTemplate<String, Order>,
    private val properties: OrderProducerProperties,
) {
    private val recentOrderIds = ArrayDeque<UUID>()

    @Scheduled(fixedRateString = "\${producer.rate-ms:2000}")
    fun emitOrder() {
        val order = buildOrder()
        kafkaTemplate.send(Topics.ORDERS, order.orderId.toString(), order)
        log.debug("Emitted order {}", order.orderId)
    }

    internal fun buildOrder(): Order {
        val orderId = selectOrderId()
        return Order(
            orderId = orderId,
            customerId = UUID.randomUUID(),
            amount = BigDecimal.valueOf(10.0 + Random.nextDouble() * 990.0).setScale(2, RoundingMode.HALF_UP),
            description = "Order ${orderId.toString().take(8)}",
        )
    }

    private fun selectOrderId(): UUID {
        if (recentOrderIds.isNotEmpty() && Random.nextDouble() < properties.duplicateProbability) {
            return recentOrderIds.random()
        }
        return UUID.randomUUID().also { id ->
            recentOrderIds.addLast(id)
            if (recentOrderIds.size > MAX_HISTORY) recentOrderIds.removeFirst()
        }
    }

    companion object {
        private const val MAX_HISTORY = 10
        private val log = LoggerFactory.getLogger(OrderProducer::class.java)
    }
}
