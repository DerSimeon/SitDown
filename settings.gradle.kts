plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
rootProject.name = "SitDown"

include("sitdown-api")
project(":sitdown-api").projectDir = file("api")
