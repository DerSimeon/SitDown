import com.vanniktech.maven.publish.JavaLibrary
import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.SonatypeHost

plugins {
    `java-library`
    alias(libs.plugins.mavenPublish)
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
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
}

mavenPublishing {
    publishToMavenCentral(SonatypeHost.CENTRAL_PORTAL, automaticRelease = false)
    // CI passes the key; without one (publishToMavenLocal) the artifacts stay unsigned.
    if (providers.gradleProperty("signingInMemoryKey").isPresent) signAllPublications()
    coordinates("lol.simeon", "sitdown-api", version.toString())
    configure(JavaLibrary(javadocJar = JavadocJar.Javadoc(), sourcesJar = true))

    pom {
        name.set("SitDown API")
        description.set(
            "Developer API for SitDown, a Paper plugin for sitting, laying down and crawling: " +
                "seat players on blocks, furniture or any location, and listen to pose enter and exit events.",
        )
        url.set("https://github.com/DerSimeon/SitDown")
        licenses {
            license {
                name.set("MIT License")
                url.set("https://opensource.org/licenses/MIT")
            }
        }
        developers {
            developer {
                id.set("DerSimeon")
                name.set("Simeon L")
            }
        }
        scm {
            url.set("https://github.com/DerSimeon/SitDown")
            connection.set("scm:git:https://github.com/DerSimeon/SitDown.git")
            developerConnection.set("scm:git:ssh://git@github.com/DerSimeon/SitDown.git")
        }
    }
}
