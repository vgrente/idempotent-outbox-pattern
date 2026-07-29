package dev.vgrente.outbox.processor

import dev.vgrente.outbox.shared.OrderEvent
import dev.vgrente.outbox.shared.Topics
import io.micrometer.core.instrument.Counter
import io.micrometer.core.instrument.MeterRegistry
import org.slf4j.LoggerFactory
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Duration
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.random.Random

@Component
class OutboxPoller(
    private val repository: OrderRepository,
    private val kafkaTemplate: KafkaTemplate<String, OrderEvent>,
    private val properties: OutboxPollerProperties,
    registry: MeterRegistry,
    private val sendTimeout: Duration = Duration.ofSeconds(10),
) {
    private val publishedCounter = Counter.builder("poc.outbox.published")
        .description("Outbox events successfully published to Kafka")
        .register(registry)

    @Scheduled(fixedRateString = "\${poller.interval-ms:5000}")
    fun poll() {
        val events = repository.findUnpublished(properties.batchSize)
        for (event in events) {
            try {
                kafkaTemplate.send(Topics.ORDER_EVENTS, event.eventId.toString(), event)
                    .get(sendTimeout.toMillis(), TimeUnit.MILLISECONDS)
            } catch (e: TimeoutException) {
                log.warn("Timed out publishing event {}, will retry next poll", event.eventId)
                continue
            }
            if (Random.nextDouble() < properties.failMarkProbability) {
                log.debug("Chaos: skipping mark-published for event {}", event.eventId)
            } else {
                repository.markPublished(event.eventId)
                publishedCounter.increment()
            }
        }
        if (events.isNotEmpty()) log.debug("Polled {} outbox events", events.size)
    }

    companion object {
        private val log = LoggerFactory.getLogger(OutboxPoller::class.java)
    }
}
