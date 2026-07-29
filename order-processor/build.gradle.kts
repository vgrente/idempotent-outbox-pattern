plugins {
    id("outbox.spring-boot-app")
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.jackson.module.kotlin)
    implementation(libs.spring.boot.starter.json)
    implementation(libs.spring.boot.starter.jdbc)
    implementation(libs.spring.kafka)
    implementation(libs.spring.boot.kafka)
    implementation(libs.spring.boot.flyway)
    implementation(libs.flyway.core)
    implementation(libs.flyway.postgresql)
    implementation(libs.micrometer.registry.otlp)
    runtimeOnly(libs.postgresql)

    testImplementation(libs.spring.kafka.test)
    testImplementation(libs.spring.boot.testcontainers)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.testcontainers.junit.jupiter)
    testImplementation(libs.mockito.kotlin)
}
