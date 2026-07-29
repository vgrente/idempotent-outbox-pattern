plugins {
    id("outbox.spring-boot-app")
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.jackson.module.kotlin)
    implementation(libs.jackson.databind)
    implementation(libs.spring.kafka)
    implementation(libs.spring.boot.kafka)
    implementation(libs.micrometer.registry.otlp)

    testImplementation(libs.spring.kafka.test)
}
