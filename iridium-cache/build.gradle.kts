plugins {
    id("java-library")
    id("iridium.java")
    id("iridium.publish")
    alias(libs.plugins.iridium.test)
}

repositories {
    mavenCentral()
}

dependencies {
    api(project(":iridium-core"))
    compileOnly(project(":iridium-codegen"))
    annotationProcessor(project(":iridium-codegen"))
    annotationProcessor(project(":iridium-core"))

    testImplementation(project(":iridium-codegen"))
    testAnnotationProcessor(project(":iridium-codegen"))
    testAnnotationProcessor(project(":iridium-core"))
}

tasks.named<JavaCompile>("compileTestJava") {
    options.compilerArgs.add("-Airidium.codegen.scope=test")
}
