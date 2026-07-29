plugins {
    `kotlin-dsl`
}

repositories {
    gradlePluginPortal()
    mavenCentral()
}

dependencies {
    implementation("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.0")
    implementation("org.jetbrains.kotlin:kotlin-allopen:2.4.0")
    implementation("org.springframework.boot:spring-boot-gradle-plugin:4.1.0")
    modules {
        module("tools.jackson.datatype:jackson-datatype-jsr310") {
            replacedBy("tools.jackson.core:jackson-databind", "JSR-310 date support is natively built into databind in Jackson 3")
        }
    }
}
