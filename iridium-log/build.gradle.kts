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
    api(project(":iridium-config"))
    api(libs.slf4j.api)
    api(libs.log4j.api)
    implementation(libs.log4j.core)
    runtimeOnly(libs.log4j.slf4j2.impl)
    runtimeOnly(libs.disruptor)
    compileOnly(project(":iridium-codegen"))
    annotationProcessor(project(":iridium-core"))
    annotationProcessor(project(":iridium-config"))
    annotationProcessor(project(":iridium-codegen"))
}
