package dev.vgrente.outbox.consumer

import org.assertj.core.api.Assertions.assertThat
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.utility.DockerImageName
import java.util.UUID

@Testcontainers
class EventRepositoryIntegrationTest {

    private val repository = EventRepository(jdbcClient)

    @BeforeEach
    fun cleanDatabase() {
        jdbcClient.sql("TRUNCATE TABLE processed_events").update()
    }

    @Test
    fun `insertIfAbsent returns true for a new event and false for a duplicate`() {
        val eventId = UUID.randomUUID()

        val first = repository.insertIfAbsent(eventId)
        val second = repository.insertIfAbsent(eventId)

        assertThat(first).isTrue()
        assertThat(second).isFalse()
    }

    companion object {
        @Container
        @JvmStatic
        private val postgres = PostgreSQLContainer(DockerImageName.parse("postgres:18.3-alpine"))

        private lateinit var jdbcClient: JdbcClient

        @BeforeAll
        @JvmStatic
        fun migrate() {
            val dataSource = DriverManagerDataSource(postgres.jdbcUrl, postgres.username, postgres.password)
            Flyway.configure().dataSource(dataSource).load().migrate()
            jdbcClient = JdbcClient.create(dataSource)
        }
    }
}
