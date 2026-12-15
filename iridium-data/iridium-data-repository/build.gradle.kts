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
    api(project(":iridium-data:iridium-data-entity"))
    api(project(":iridium-data:iridium-data-specification"))

    compileOnly(project(":iridium-codegen"))
    testImplementation(project(":iridium-codegen"))
    annotationProcessor(project(":iridium-codegen"))
    testAnnotationProcessor(project(":iridium-codegen"))
    testAnnotationProcessor(project(":iridium-validation"))
}

tasks.test {
    useJUnitPlatform()
}
