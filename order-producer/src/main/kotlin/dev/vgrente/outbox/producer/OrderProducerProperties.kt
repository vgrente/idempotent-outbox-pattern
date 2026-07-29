package dev.vgrente.outbox.producer

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "producer")
data class OrderProducerProperties(
    val rateMs: Long,
    val duplicateProbability: Double,
)