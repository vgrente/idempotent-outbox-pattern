package dev.vgrente.outbox.consumer

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

@SpringBootApplication
class EventConsumerApplication

fun main(args: Array<String>) {
    runApplication<EventConsumerApplication>(*args)
}