pluginManagement {
    repositories {
        mavenLocal()
        maven("https://maven.iridium4j.io/releases")
        maven("https://artifacts.int.yyuh.de/repository/maven-public")
        gradlePluginPortal()
    }
}

plugins {
    id("iridium.settings") version "27.0.0"
}

rootProject.name = "iridium-framework"

include("iridium")
include("iridium-core")
include("iridium-log")
include("iridium-web")
include("iridium-codegen")
include("iridium-config")
include("iridium-event")
include("iridium-validation")
include("iridium-serialization")
include("iridium-ws")
include("iridium-messaging")
include("iridium-data")
include("iridium-data:iridium-data-migration")
include("iridium-data:iridium-data-entity")
include("iridium-data:iridium-data-specification")
include("iridium-data:iridium-data-repository")
include("iridium-hot-reloading")
include("iridium-bom")
