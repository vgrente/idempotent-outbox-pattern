import org.gradle.kotlin.dsl.assign
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    kotlin("jvm")
    kotlin("plugin.spring")
}

repositories {
    mavenCentral()
}

dependencies {
    "implementation"(platform("org.springframework.boot:spring-boot-dependencies:${libraries.findVersion("springBoot").get()}"))

    // jackson-module-kotlin:3.2.0's own module metadata requires jackson-annotations:2.22
    // (the legacy 2.x line, not a 3.0-rcN release): jackson-databind:3.2.0 still statically
    // references classes like JsonSerializeAs that only exist there. Without this constraint,
    // Spring's BOM bumps the transitive request up to a broken/incompatible jackson-annotations
    // 3.0-rc2 (whose Gradle module metadata also points at a nonexistent jackson-bom groupId).
    constraints {
        add("implementation", "com.fasterxml.jackson.core:jackson-annotations") {
            version { strictly("2.22") }
        }
    }
}

configure<KotlinJvmProjectExtension>{
    jvmToolchain(25)
}

tasks.withType<KotlinCompile>{
    compilerOptions {
        jvmTarget = JvmTarget.JVM_25
        freeCompilerArgs.addAll("-Xjsr305=strict", "-Xannotation-default-target=param-property")
    }
}


tasks.withType<Test> {
    useJUnitPlatform()
    // Ryuk's self-mount trick can't reach a Podman machine's forwarded API socket from inside its
    // own container; Testcontainers only reads this switch from the environment, not from
    // ~/.testcontainers.properties, so it's set here rather than per-developer machine config.
    environment("TESTCONTAINERS_RYUK_DISABLED", "true")
}
