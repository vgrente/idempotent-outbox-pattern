package dev.vgrente.outbox.processor

import dev.vgrente.outbox.shared.Order
import dev.vgrente.outbox.shared.Topics
import org.slf4j.LoggerFactory
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.kafka.support.Acknowledgment
import org.springframework.stereotype.Component

@Component
class OrderConsumer(private val processingService: OrderProcessingService) {

    @KafkaListener(topics = [Topics.ORDERS])
    fun consume(order: Order, acknowledgment: Acknowledgment) {
        processingService.process(order)
        acknowledgment.acknowledge()
        log.debug("Acknowledged order {}", order.orderId)
    }

    companion object {
        private val log = LoggerFactory.getLogger(OrderConsumer::class.java)
    }
}