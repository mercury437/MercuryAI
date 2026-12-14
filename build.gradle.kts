import org.jetbrains.intellij.platform.gradle.IntelliJPlatformType
import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    id("org.jetbrains.kotlin.jvm") version "2.2.21"
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = "com.mercury"
version = "1.1.0"

val developmentIde = providers.gradleProperty("developmentIde").orElse("pycharm")
val verificationProduct = providers.gradleProperty("verificationProduct").orElse("all")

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
    implementation("org.commonmark:commonmark:0.24.0")
    implementation("org.commonmark:commonmark-ext-gfm-tables:0.24.0")
    implementation("org.commonmark:commonmark-ext-gfm-strikethrough:0.24.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.opentest4j:opentest4j:1.3.0")

    intellijPlatform {
        if (developmentIde.get() == "idea") intellijIdeaCommunity("2023.3") else pycharmProfessional("2023.3")
        pluginVerifier()
        testFramework(TestFrameworkType.Platform)
    }
}

intellijPlatform {
    pluginVerification {
        ides {
            if (verificationProduct.get() != "idea") {
                create(IntelliJPlatformType.PyCharmProfessional, "2023.3")
                create(IntelliJPlatformType.PyCharmProfessional, providers.gradleProperty("currentPyCharm").orElse("2026.3.1").get())
            }
            if (verificationProduct.get() != "pycharm") {
                create(IntelliJPlatformType.IntellijIdeaCommunity, "2023.3")
                create(IntelliJPlatformType.IntellijIdea, providers.gradleProperty("currentIdea").orElse("2026.3.1").get())
            }
        }
    }

    pluginConfiguration {
        name = "Mercury AI"

        version = project.version.toString()

        description = """
            AI coding assistant for JetBrains PyCharm and IntelliJ IDEA.
            Stream conversations, analyze code, generate code and tests, and review suggested fixes.
            Choose which editor fragments and project files to send to your configured provider.
        """.trimIndent()

        changeNotes = providers.fileContents(layout.projectDirectory.file("CHANGELOG.md"))
            .asText.map { markdown ->
                markdown.lineSequence()
                    .dropWhile { !it.startsWith("## ") }
                    .drop(1)
                    .takeWhile { !it.startsWith("## ") }
                    .filter { it.startsWith("- ") }
                    .joinToString(prefix = "<ul>", postfix = "</ul>", separator = "") {
                        "<li>${it.removePrefix("- ")}</li>"
                    }
            }

        vendor {
            name = "MercuryAI"
        }

        ideaVersion {
            sinceBuild = "233"
        }
    }
}
