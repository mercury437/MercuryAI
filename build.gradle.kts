plugins {
    id("org.jetbrains.kotlin.jvm") version "2.2.21"
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = "com.mercury"
version = "0.1.0"

kotlin {
    // Compile with Java 17 so the plugin runs in PyCharm 2023.3 and newer.
    jvmToolchain(17)
    compilerOptions {
        // Keep generated classes compatible with the Java 17 runtime.
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        // Mercury AI currently uses only IntelliJ Platform APIs, not PyCharm-specific APIs.
        // Build against the matching IntelliJ IDEA Community platform and run it in PyCharm.
        intellijIdeaCommunity("2023.3.4")
        pluginVerifier()
        zipSigner()
    }
}

intellijPlatform {
    pluginConfiguration {
        name = "Mercury AI"
        version = project.version.toString()
        description = "AI coding assistant for JetBrains PyCharm."
        vendor {
            name = "MercuryAI"
        }
        ideaVersion {
            sinceBuild = "233"
        }
    }
}
