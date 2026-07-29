import org.gradle.kotlin.dsl.withType

plugins {
    id("outbox.kotlin-common")
}

group = "io.vgrente"
version = "unspecified"


tasks.withType<Test> {
    useJUnitPlatform()
}