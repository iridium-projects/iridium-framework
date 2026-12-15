plugins {
    `java-platform`
    `maven-publish`
}

dependencies {
    constraints {
        api(project(":iridium-core"))
        api(project(":iridium-log"))
        api(project(":iridium-web"))
        api(project(":iridium-codegen"))
        api(project(":iridium-config"))
        api(project(":iridium-validation"))
        api(project(":iridium-serialization"))
        api(project(":iridium-hot-reloading"))
    }
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["javaPlatform"])
        }
    }
}
