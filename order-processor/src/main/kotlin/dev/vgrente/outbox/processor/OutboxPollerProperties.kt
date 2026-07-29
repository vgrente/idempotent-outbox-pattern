package dev.vgrente.outbox.processor

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "poller")
data class OutboxPollerProperties(
    val intervalMs: Long,
    val failMarkProbability: Double,
    val batchSize: Int,
)