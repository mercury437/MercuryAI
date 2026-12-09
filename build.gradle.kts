plugins {
    id("org.jetbrains.kotlin.jvm") version "2.2.21"
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = "com.mercury"
version = "0.1.0"

kotlin {
    jvmToolchain(17)
}

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        pycharmProfessional("2023.3.4")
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
