plugins {
    id("iridium.test")
    id("iridium.java") apply false
    id("iridium.publish") apply false
}

group = "io.iridium4j.internal"
version = "27.0.0"

subprojects {
    pluginManager.withPlugin("java") {
        dependencies.add("testImplementation", iridiumLibs.archunit.junit5)
    }
}

tasks.register("pushLocal") {
    group = "iridium"
    description = "Publishes all iridium-framework modules and BOM to Maven Local."
    dependsOn(subprojects.map { "${it.path}:publishToMavenLocal" })
}
