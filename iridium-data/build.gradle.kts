plugins {
    id("java")
    id("iridium.common-convention")
}

dependencies {
    api(project(":iridium-data:iridium-data-entity"))
    api(project(":iridium-data:iridium-data-migration"))
    api(project(":iridium-data:iridium-data-specification"))
    api(project(":iridium-data:iridium-data-repository"))
}
