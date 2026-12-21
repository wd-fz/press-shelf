import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm")
    kotlin("plugin.compose")
    id("org.jetbrains.compose")
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
java { targetCompatibility = JavaVersion.VERSION_17 }

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    testImplementation(kotlin("test"))
    testImplementation("org.jetbrains.compose.ui:ui-test-desktop:1.10.3")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
}

compose.desktop {
    application {
        mainClass = "org.pressshelf.MainKt"
        jvmArgs("-Djava.net.useSystemProxies=true")
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "PressShelf"
            packageVersion = "1.0.0"
            description = "Find reading material and prepare classroom handouts"
            vendor = "PressShelf"
            modules("java.sql", "java.naming", "jdk.crypto.ec", "jdk.unsupported", "jdk.charsets")
            if (System.getProperty("os.name").startsWith("Windows")) {
                // Allow managed installations to use the Windows root store
                // when selected by their administrator through JSSE settings.
                modules("jdk.crypto.mscapi")
            }
            windows {
                iconFile.set(project.file("icons/press-shelf.ico"))
                menu = true
                shortcut = true
                perUserInstall = true
                upgradeUuid = "dfe125ee-7174-4cdd-b788-312cf2730fad"
            }
        }
    }
}
