package dev.vgrente.outbox.producer

import dev.vgrente.outbox.shared.Order
import dev.vgrente.outbox.shared.Topics
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentCaptor
import org.mockito.Mock
import org.mockito.Mockito.verify
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.kafka.core.KafkaTemplate

@ExtendWith(MockitoExtension::class)
class OrderProducerTest {

    @Mock
    private lateinit var kafkaTemplate: KafkaTemplate<String, Order>

    @Test
    fun `generates a fresh order id on each call when duplicate probability is 0`() {
        val producer = producerWith(duplicateProbability = 0.0)

        val first = producer.buildOrder()
        val second = producer.buildOrder()

        assertThat(first.orderId).isNotEqualTo(second.orderId)
    }

    @Test
    fun `reuses a recent order id when duplicate probability is 1`() {
        val producer = producerWith(duplicateProbability = 1.0)

        val first = producer.buildOrder()
        val second = producer.buildOrder()

        assertThat(second.orderId).isEqualTo(first.orderId)
    }

    @Test
    fun `generates a valid order id on first call even with duplicate probability 1 and empty history`() {
        val producer = producerWith(duplicateProbability = 1.0)

        val order = producer.buildOrder()

        assertThat(order.orderId).isNotNull()
    }

    @Test
    fun `emits order to orders topic keyed by order id`() {
        val producer = producerWith(duplicateProbability = 0.0)
        producer.emitOrder()

        val topicCaptor = ArgumentCaptor.forClass(String::class.java)
        val keyCaptor = ArgumentCaptor.forClass(String::class.java)
        val valueCaptor = ArgumentCaptor.forClass(Order::class.java)
        verify(kafkaTemplate).send(topicCaptor.capture(), keyCaptor.capture(), valueCaptor.capture())

        assertThat(topicCaptor.value).isEqualTo(Topics.ORDERS)
        assertThat(keyCaptor.value).isEqualTo(valueCaptor.value.orderId.toString())
    }

    private fun producerWith(duplicateProbability: Double) =
        OrderProducer(kafkaTemplate, OrderProducerProperties(rateMs = 1000, duplicateProbability = duplicateProbability))
}