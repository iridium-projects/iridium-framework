plugins {
    id("java")
    id("iridium.java")
    id("iridium.publish")
    alias(libs.plugins.iridium.test)
}

repositories {
    mavenCentral()
}

dependencies() {
    api(libs.slf4j.api)
    compileOnly(project(":iridium-codegen"))
    testImplementation(project(":iridium-codegen"))
    compileOnly(project(":iridium-log"))
    annotationProcessor(project(":iridium-codegen"))
}
