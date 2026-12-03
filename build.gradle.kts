import xyz.jpenilla.resourcefactory.bukkit.Permission
import xyz.jpenilla.runpaper.task.RunServer

plugins {
    alias(libs.plugins.kotlin)
    alias(libs.plugins.kotlinx.serialization)
    alias(libs.plugins.shadow)
    alias(libs.plugins.run.paper)
    alias(libs.plugins.resource.factory)
    alias(libs.plugins.gremlin)
}

group = "lol.simeon"
// Release version comes from the publish tag (v1.2.3 -> 1.2.3); the Central Portal rejects SNAPSHOTs.
version = providers.gradleProperty("sitdown.version").orElse("1.0.0").get()

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.codemc.io/repository/maven-releases/")
}

dependencies {
    compileOnly(libs.paper.api)
    implementation(project(":sitdown-api"))
    // Shaded + relocated (PacketEvents' recommended setup). Paper provides Adventure's api/key,
    // but not its NBT module, nor (on 26.x) examination, which PacketEvents needs.
    implementation(libs.packetevents.spigot) {
        exclude(group = "net.kyori", module = "adventure-api")
        exclude(group = "net.kyori", module = "adventure-key")
    }

    runtimeDownload(libs.kotlin.stdlib)
    runtimeDownload(libs.kocon)
    runtimeDownload(libs.polyglot.paper)

    testImplementation(libs.testify.junit)
    testImplementation(kotlin("test"))
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

kotlin {
    jvmToolchain(25)
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_25)
        freeCompilerArgs.addAll("-Xno-param-assertions", "-Xno-call-assertions", "-Xno-receiver-assertions")
    }
}

val java25Launcher = javaToolchains.launcherFor {
    languageVersion.set(JavaLanguageVersion.of(25))
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(25)
}

configurations.compileOnly {
    extendsFrom(configurations.runtimeDownload.get())
}

paperPluginYaml {
    name = "SitDown"
    main = "lol.simeon.sitdown.SitDownPlugin"
    loader = "lol.simeon.sitdown.boot.SitDownPluginLoader"
    apiVersion = "1.21.11"
    authors.add("Simeon")
    description = "Sit, lay and crawl anywhere: stairs, slabs, carpets, custom blocks and furniture."

    permissions {
        register("sitdown.sit") {
            description = "Use /sit."
            default = Permission.Default.TRUE
        }
        register("sitdown.sit.click") {
            description = "Sit by right-clicking a seat block or furniture."
            default = Permission.Default.TRUE
        }
        register("sitdown.lay") {
            description = "Use /lay."
            default = Permission.Default.TRUE
        }
        register("sitdown.crawl") {
            description = "Use /crawl."
            default = Permission.Default.TRUE
        }
        register("sitdown.reload") {
            description = "Use /sitdown reload."
            default = Permission.Default.OP
        }
        register("sitdown.*") {
            description = "Every SitDown permission."
            default = Permission.Default.OP
            children.putAll(
                listOf("sitdown.sit", "sitdown.sit.click", "sitdown.lay", "sitdown.crawl", "sitdown.reload")
                    .associateWith { true },
            )
        }
    }
}

gremlin {
    defaultJarRelocatorDependencies.set(true)
    defaultGremlinRuntimeDependency.set(true)
}

tasks.jar {
    archiveClassifier.set("plain")
}

tasks.shadowJar {
    archiveBaseName.set("SitDown")
    archiveClassifier.set("")
    duplicatesStrategy = DuplicatesStrategy.INCLUDE
    relocate("com.github.retrooper.packetevents", "lol.simeon.sitdown.libs.packetevents.api")
    relocate("io.github.retrooper.packetevents", "lol.simeon.sitdown.libs.packetevents.impl")
}

tasks.withType<RunServer> {
    // ./gradlew runServer -PmcVersion=26.2 tests another version in its own run-<version> folder,
    // so a newer version never upgrades the main run/ world.
    val testVersion = providers.gradleProperty("mcVersion").orNull
    minecraftVersion(testVersion ?: "1.21.11")
    if (testVersion != null) runDirectory.set(layout.projectDirectory.dir("run-$testVersion"))
    javaLauncher.set(java25Launcher)
}

// Testify boots real Paper servers, so these tests are opt-in: ./gradlew test -PrealTests
// Add -PmcVersion=26.3 to test another Minecraft version.
val testPluginJar = tasks.register<Copy>("testPluginJar") {
    from(tasks.shadowJar)
    into(layout.buildDirectory.dir("test-plugin"))
    rename { "SitDown.jar" }
}

tasks.test {
    useJUnitPlatform()
    dependsOn(testPluginJar)
    onlyIf("real server tests need -PrealTests") { providers.gradleProperty("realTests").isPresent }
    providers.gradleProperty("mcVersion").orNull?.let { systemProperty("testify.version", it) }
    javaLauncher.set(java25Launcher)
}
