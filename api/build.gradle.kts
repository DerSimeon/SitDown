plugins {
    `java-library`
    `maven-publish`
}

group = "lol.simeon"
version = rootProject.version

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly(libs.paper.api)
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
    withSourcesJar()
    withJavadocJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
}

publishing {
    publications.create<MavenPublication>("maven") {
        from(components["java"])
    }
}
