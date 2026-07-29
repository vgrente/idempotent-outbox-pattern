package dev.vgrente.outbox.consumer

import dev.vgrente.outbox.shared.OrderEvent
import dev.vgrente.outbox.shared.Topics
import org.slf4j.LoggerFactory
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.kafka.support.Acknowledgment
import org.springframework.stereotype.Component

@Component
class EventConsumer(private val processingService: EventProcessingService) {

    @KafkaListener(topics = [Topics.ORDER_EVENTS])
    fun consume(event: OrderEvent, acknowledgment: Acknowledgment) {
        processingService.process(event)
        acknowledgment.acknowledge()
        log.debug("Acknowledged event {}", event.eventId)
    }

    companion object {
        private val log = LoggerFactory.getLogger(EventConsumer::class.java)
    }
}
