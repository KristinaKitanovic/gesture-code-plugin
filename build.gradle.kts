plugins {
    id("java")
    kotlin("jvm") version "2.1.0"
    id("org.jetbrains.intellij.platform") version "2.7.1"
}

group = "com.example"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

// Configure IntelliJ Platform Gradle Plugin
dependencies {
    intellijPlatform {
        create("IC", "2025.1.4.1")
        testFramework(org.jetbrains.intellij.platform.gradle.TestFrameworkType.Platform)
    }

    implementation(kotlin("stdlib-jdk8"))

    // === OVO DODAJEMO ===
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.json:json:20240303")
}


intellijPlatform {
    pluginConfiguration {
        ideaVersion {
            sinceBuild = "251"
        }
        changeNotes = """
            Initial version
        """.trimIndent()
    }
}

// ---------- DODAJ OVDE ----------
java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21)) // usklađuje se sa Kotlin JVM target
    }
}
// ---------- KRAJ DODATKA ----------

tasks {
    withType<JavaCompile> {
        // možeš dodati dodatne opcije ako treba
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
    jvmToolchain(21) // isto što i java toolchain
}
