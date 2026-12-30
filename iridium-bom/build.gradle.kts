plugins {
    `java-platform`
    id("iridium.publish")
}

dependencies {
    constraints {
        api(project(":iridium"))
        api(project(":iridium-core"))
        api(project(":iridium-log"))
        api(project(":iridium-web"))
        api(project(":iridium-codegen"))
        api(project(":iridium-config"))
        api(project(":iridium-validation"))
        api(project(":iridium-serialization"))
        api(project(":iridium-event"))
        api(project(":iridium-ws"))
        api(project(":iridium-messaging"))
        api(project(":iridium-security"))
        api(project(":iridium-cache"))
        api(project(":iridium-test"))
    }
}
