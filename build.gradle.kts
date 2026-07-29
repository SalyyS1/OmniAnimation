plugins {
    kotlin("jvm") version "2.1.0"
    id("com.gradleup.shadow") version "9.0.0-beta4"
    id("com.modrinth.minotaur") version "2.8.7"
}

group = "com.omni"
version = "1.0.0"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://mvn.lumine.io/repository/maven-public/")
}

dependencies {
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.1.0")

    compileOnly("io.papermc.paper:paper-api:1.21.4-R0.1-SNAPSHOT")
    compileOnly("com.ticxo.modelengine:ModelEngine:R4.1.1")

    testImplementation(kotlin("test"))
    testImplementation("io.papermc.paper:paper-api:1.21.4-R0.1-SNAPSHOT")
}

kotlin {
    jvmToolchain(21)
}

tasks {
    jar { enabled = false }

    test { useJUnitPlatform() }

    shadowJar {
        archiveClassifier.set("")
        archiveFileName.set("OmniAnimation-${project.version}.jar")
        relocate("kotlin", "com.omni.animation.libs.kotlin")
    }

    assemble { dependsOn(shadowJar) }

    processResources {
        val props = mapOf("version" to version)
        inputs.properties(props)
        filesMatching("plugin.yml") { expand(props) }
    }
}

modrinth {
    token.set(System.getenv("MODRINTH_TOKEN") ?: "")
    projectId.set("omnianimation")
    versionNumber.set(project.version.toString())
    versionName.set("OmniAnimation ${project.version}")
    versionType.set("release")
    uploadFile.set(tasks.shadowJar)
    gameVersions.addAll(
        "1.21", "1.21.1", "1.21.2", "1.21.3", "1.21.4",
        "1.21.5", "1.21.6", "1.21.7", "1.21.8", "1.21.9", "1.21.10", "1.21.11",
    )
    loaders.addAll("paper", "purpur")
    changelog.set(System.getenv("RELEASE_CHANGELOG") ?: "Release ${project.version}")
    syncBodyFrom.set(rootProject.file("README.md").readText())
}
