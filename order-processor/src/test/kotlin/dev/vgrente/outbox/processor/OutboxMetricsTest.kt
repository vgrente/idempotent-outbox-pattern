package dev.vgrente.outbox.processor

import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.BDDMockito.given
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class OutboxMetricsTest {

    @Mock private lateinit var repository: OrderRepository

    private val registry = SimpleMeterRegistry()

    @Test
    fun `pending gauge reads unpublished count from repository`() {
        given(repository.countPending()).willReturn(7.0)
        OutboxMetrics(repository, registry)

        val value = registry.get("poc.outbox.pending").gauge().value()

        assertThat(value).isEqualTo(7.0)
    }
}