plugins {
    id("java")
    id("iridium.java")
    id("iridium.publish")
}

dependencies {
    api(project(":iridium-data:iridium-data-entity"))
    api(project(":iridium-data:iridium-data-migration"))
    api(project(":iridium-data:iridium-data-specification"))
    api(project(":iridium-data:iridium-data-repository"))
}
