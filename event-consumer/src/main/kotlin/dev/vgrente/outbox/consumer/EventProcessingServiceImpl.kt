package dev.vgrente.outbox.consumer

import dev.vgrente.outbox.shared.OrderEvent
import io.micrometer.core.instrument.Counter
import io.micrometer.core.instrument.MeterRegistry
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional
class EventProcessingServiceImpl(
    private val repository: EventRepository,
    registry: MeterRegistry,
) : EventProcessingService {

    private val duplicatesCounter = Counter.builder("poc.consumer.duplicates.skipped")
        .tag("consumer", "event-consumer")
        .description("Duplicate events absorbed by the idempotent insert")
        .register(registry)

    override fun process(event: OrderEvent) {
        val isNew = repository.insertIfAbsent(event.eventId)
        if (isNew) {
            log.debug("Processed new event {}", event.eventId)
        } else {
            duplicatesCounter.increment()
            log.debug("Duplicate event {}, skipping", event.eventId)
        }
    }

    companion object {
        private val log = LoggerFactory.getLogger(EventProcessingServiceImpl::class.java)
    }
}
