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
    api(project(":iridium-core"))
    api(project(":iridium-messaging"))
    api(project(":iridium-config"))
    api(project(":iridium-validation"))
    api(project(":iridium-serialization"))
    compileOnly(project(":iridium-codegen"))
    testImplementation(project(":iridium-codegen"))
    annotationProcessor(project(":iridium-core"))
    annotationProcessor(project(":iridium-config"))
    annotationProcessor(project(":iridium-codegen"))
}
