plugins {
    id("java")
    id("iridium.java")
    id("iridium.publish")
    alias(libs.plugins.iridium.test)
}

repositories {
    mavenCentral()
}

dependencies {
    api(project(":iridium-core"))
    api(project(":iridium-web"))
}

tasks.jar {
    manifest {
        attributes(
            "Premain-Class" to "cc.asylum.iridium.reloading.agent.HotReloadingAgent",
            "Agent-Class" to "cc.asylum.iridium.reloading.agent.HotReloadingAgent",
            "Can-Redefine-Classes" to "true",
        )
    }
}
