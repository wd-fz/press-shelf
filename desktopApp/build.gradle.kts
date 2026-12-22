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
    implementation("org.jetbrains.compose.ui:ui:1.13.0")
    implementation("org.jetbrains.compose.foundation:foundation:1.13.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    testImplementation(kotlin("test"))
    testImplementation("io.ktor:ktor-client-core:3.4.3")
    testImplementation("org.jetbrains.compose.ui:ui-test-desktop:1.13.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
}

compose.desktop {
    application {
        mainClass = "org.wd_fz.pressshelf.MainKt"
        jvmArgs("-Djava.net.useSystemProxies=true")
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            appResourcesRootDir.set(layout.buildDirectory.dir("viewerResources"))
            packageName = "PressShelf"
            packageVersion = providers.gradleProperty("pressShelfVersion").get()
            description = "Search, read and edit articles offline"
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

if (System.getProperty("os.name").startsWith("Windows")) {
    val publisherViewer by tasks.registering(Exec::class) {
        inputs.files(fileTree("viewer") { include("*.cs", "*.csproj") })
        val target = layout.buildDirectory.dir("viewerResources/windows-x64/viewer")
        outputs.dir(target)
        commandLine("dotnet", "publish", "viewer/PressViewer.csproj", "-c", "Release", "-o", target.get().asFile.absolutePath)
    }
    tasks.matching { it.name == "prepareAppResources" || it.name == "createDistributable" }.configureEach {
        dependsOn(publisherViewer)
    }
}
