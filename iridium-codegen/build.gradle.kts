plugins {
    id("java")
    id("iridium.java")
    id("iridium.publish")
    alias(libs.plugins.iridium.test)
}

repositories {
    mavenCentral()
    maven {
        url = uri("https://maven.iridium4j.io/releases")
    }
}

dependencies() {
    api(libs.forgery.jodist)
}
