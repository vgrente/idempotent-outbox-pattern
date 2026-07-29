package dev.vgrente.outbox.processor

import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.stereotype.Component

@Component
class OutboxMetrics(repository: OrderRepository, registry: MeterRegistry) {

    init {
        Gauge.builder("poc.outbox.pending", repository, OrderRepository::countPending)
            .description("Outbox events waiting to be published")
            .register(registry)
    }
}
