plugins {
    alias(libs.plugins.iridium.test)
}

group = "cc.asylum.internal"
version = "0.0.0"

gradle.projectsEvaluated {
    subprojects {
        extensions.findByType(PublishingExtension::class.java)?.let { publishing ->
            publishing.repositories.clear()
            publishing.repositories.maven {
                name = "nexusDeploy"
                url = uri(
                    if (version.toString().endsWith("-SNAPSHOT")) {
                        "https://nexus.int.yyuh.de/repository/maven-snapshots"
                    } else {
                        "https://nexus.int.yyuh.de/repository/maven-releases"
                    },
                )
                credentials(PasswordCredentials::class.java) {
                    username = providers.gradleProperty("nexusUsername").orNull
                    password = providers.gradleProperty("nexusPassword").orNull
                }
            }
        }
        tasks.withType(PublishToMavenRepository::class.java).configureEach {
            enabled = repository.name == "nexusDeploy"
        }
    }
}
