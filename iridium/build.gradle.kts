plugins {
    id("iridium.java")
    id("iridium.publish")
    alias(libs.plugins.iridium.test)
}

repositories {
    mavenCentral()
}

dependencies {
    api(project(":iridium-core"))
    api(project(":iridium-event"))
    api(project(":iridium-log"))
    api(project(":iridium-web"))
    api(project(":iridium-config"))
    api(project(":iridium-validation"))
    api(project(":iridium-serialization"))
}
