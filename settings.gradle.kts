pluginManagement {
    includeBuild("build-logic")
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "idempotent-outbox-pattern"

include("shared")
include("order-producer")
include("order-processor")
include("event-consumer")
