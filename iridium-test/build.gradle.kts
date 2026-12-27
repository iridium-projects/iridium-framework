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
    api(iridiumLibs.junit.jupiter)
    api(iridiumLibs.mockito.core)
    api(iridiumLibs.mockito.junit.jupiter)

    testImplementation(project(":iridium-config"))
    testImplementation(project(":iridium-event"))
    testImplementation(project(":iridium-validation"))
    testImplementation(project(":iridium-web"))
    testImplementation(project(":iridium-ws"))

    testCompileOnly(project(":iridium-codegen"))
    testAnnotationProcessor(project(":iridium-codegen"))
    testAnnotationProcessor(project(":iridium-core"))
    testAnnotationProcessor(project(":iridium-config"))
    testAnnotationProcessor(project(":iridium-event"))
    testAnnotationProcessor(project(":iridium-validation"))
    testAnnotationProcessor(project(":iridium-web"))
    testAnnotationProcessor(project(":iridium-ws"))
}
