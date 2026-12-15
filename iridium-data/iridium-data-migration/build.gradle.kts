plugins {
    id("java")
    id("iridium.common-convention")
    alias(libs.plugins.iridium.test)
}

repositories {
    mavenCentral()
}

dependencies {
    api(project(":iridium-core"))

    compileOnly(project(":iridium-codegen"))
    testImplementation(project(":iridium-codegen"))
    annotationProcessor(project(":iridium-codegen"))
}

tasks.test {
    useJUnitPlatform()
}
