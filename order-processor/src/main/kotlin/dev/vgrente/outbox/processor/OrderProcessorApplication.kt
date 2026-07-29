package dev.vgrente.outbox.processor

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication
import org.springframework.scheduling.annotation.EnableScheduling

@SpringBootApplication
@EnableScheduling
@ConfigurationPropertiesScan
class OrderProcessorApplication

fun main(args: Array<String>) {
    runApplication<OrderProcessorApplication>(*args)
}
