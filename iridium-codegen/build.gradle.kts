plugins {
    id("java")
    id("iridium.java")
    id("iridium.publish")
    alias(libs.plugins.iridium.test)
}

dependencies() {
    api(libs.forgery.jodist)
}
