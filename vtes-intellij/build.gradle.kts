plugins {
    id("java")
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = "com.github.enerccio.vtes"
version = "0.1.0"

repositories {
    mavenCentral()
    intellijPlatform { defaultRepositories() }
}

// The IDE runs on Java 25, so the bytecode must be at most 25 whatever JDK compiles it.
java {
    toolchain { languageVersion = JavaLanguageVersion.of(26) }
}

tasks.withType<JavaCompile> { options.release = 25 }

dependencies {
    testImplementation("junit:junit:4.13.2")
    intellijPlatform {
        testFramework(org.jetbrains.intellij.platform.gradle.TestFrameworkType.Platform)
        // Build against the IDE installed on this machine, so nothing large is downloaded. Override with
        // -PideaPath=... ; to build against a downloadable IDE instead, replace this with intellijIdeaCommunity("2025.2").
        local(providers.gradleProperty("ideaPath").orElse("/Users/enerccio/Applications/IntelliJ IDEA.app").get())
    }
}

intellijPlatform {
    pluginConfiguration {
        name = "VTES Card Scripts"
        ideaVersion {
            sinceBuild = "252"
            untilBuild = provider { null }
        }
    }
    buildSearchableOptions = false
}
