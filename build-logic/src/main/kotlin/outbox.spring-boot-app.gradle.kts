plugins {
    id("outbox.kotlin-common")
    id("org.springframework.boot")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

dependencies {
    // The BOM platform import in outbox.kotlin-common only reaches "implementation"
    // (and what extends it). "developmentOnly" doesn't extend implementation, so Arconia's
    // dev-services artifacts would otherwise pull in their own transitive spring-boot-testcontainers
    // version, which broke @ServiceConnection resolution for the Kafka dev service.
    "developmentOnly"(platform("org.springframework.boot:spring-boot-dependencies:${libraries.findVersion("springBoot").get()}"))

    "implementation"(libraries.findLibrary("kotlin-reflect").get())
    "implementation"(libraries.findLibrary("spring-boot-starter").get())
    "implementation"(libraries.findLibrary("spring-boot-starter-actuator").get())
    "testImplementation"(libraries.findLibrary("spring-boot-starter-test").get())
}
