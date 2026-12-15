import javax.inject.Inject

plugins {
    id("java")
    id("iridium.java")
    id("iridium.publish")
    alias(libs.plugins.iridium.test)
}

repositories {
    mavenCentral()
}

val jmh = sourceSets.create("jmh") {
    java.srcDir("src/jmh/java")
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}

configurations.named(jmh.implementationConfigurationName) {
    extendsFrom(configurations.implementation.get())
}

configurations.named(jmh.runtimeOnlyConfigurationName) {
    extendsFrom(configurations.runtimeOnly.get())
}

dependencies {
    api(project(":iridium-core"))
    api(project(":iridium-config"))
    compileOnly(project(":iridium-codegen"))
    testImplementation(project(":iridium-codegen"))
    annotationProcessor(project(":iridium-codegen"))
    api(libs.jctools)
    "jmhImplementation"(libs.jmh.core)
    "jmhAnnotationProcessor"(libs.jmh.generator)
}

tasks.register<JavaExec>("jmh") {
    group = "verification"
    description = "Runs EventBus JMH benchmarks."
    classpath = jmh.runtimeClasspath
    mainClass.set("org.openjdk.jmh.Main")
    val includes = providers.gradleProperty("jmh.includes").orElse("EventBus")
    argumentProviders.add(objects.newInstance(JmhArguments::class.java, includes).apply {
        report.set(layout.buildDirectory.file("reports/jmh/results.json"))
    })
}

abstract class JmhArguments @Inject constructor(
    private val includes: Provider<String>,
) : CommandLineArgumentProvider {

    @get:OutputFile
    abstract val report: RegularFileProperty

    @get:Input
    val pattern: Provider<String>
        get() = includes

    override fun asArguments(): Iterable<String> {
        report.get().asFile.parentFile.mkdirs()
        return listOf("-rf", "json", "-rff", report.get().asFile.absolutePath) +
                includes.get().split(" ").filter { it.isNotEmpty() }
    }
}
