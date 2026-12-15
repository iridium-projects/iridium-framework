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
    api(project(":iridium-validation"))

    testImplementation(project(":iridium-codegen"))
    testAnnotationProcessor(project(":iridium-codegen"))
    testAnnotationProcessor(project(":iridium-validation"))
}

tasks.test {
    useJUnitPlatform()
}
