
plugins {
    id("org.jetbrains.kotlin.jvm") version "2.2.21"
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = "com.mercury"
version = "0.1.0"

kotlin {
    jvmToolchain(17)

    compilerOptions {
        jvmTarget.set(
            org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
        )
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
        intellijIdeaCommunity("2023.3.4")
        pluginVerifier()
        zipSigner()
    }
}

intellijPlatform {
    pluginConfiguration {
        name = "Mercury AI"

        version = project.version.toString()

        description = """
            AI coding assistant for JetBrains PyCharm.
            Integrated AI chat for software development.
        """.trimIndent()

        vendor {
            name = "MercuryAI"
        }

        ideaVersion {
            sinceBuild = "233"
        }
    }
}
