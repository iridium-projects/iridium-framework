pluginManagement {
    plugins {
        id("iridium.test") version "0.0.5"
    }

    if (settings.rootDir.name != "iridium") {
        val local = file("../iridium-conventions")
        if (local.resolve("settings.gradle.kts").isFile) {
            includeBuild(local)
        }
    }

    if (settings.rootDir.name != "iridium") {
        val local = file("../forgery")
        if (local.resolve("settings.gradle.kts").isFile) {
            includeBuild(local)
        }
    }

    repositories {
//        maven {
//            url = uri("https://nexus.int.yyuh.de/repository/maven-public")
//        }
//        maven {
//            url = uri("https://nexus.int.yyuh.de/repository/maven-snapshots")
//        }
//        maven {
//            url = uri("https://maven.iridium4j.io/releases")
//        }
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "iridium"

include("iridium-core")
include("iridium-log")
include("iridium-web")
include("iridium-codegen")
include("iridium-config")
include("iridium-event")

gradle.beforeProject {
    group = "cc.asylum"
    version = "0.0.1"
    if (path != ":") {
        tasks.register("prepareKotlinBuildScriptModel")
    }
}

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