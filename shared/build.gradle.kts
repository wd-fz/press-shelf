import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("multiplatform")
    kotlin("plugin.compose")
    kotlin("plugin.serialization")
    id("com.android.kotlin.multiplatform.library")
}

// Package the same license text that GitHub shows at the repository root.
val licenseResources by tasks.registering(Sync::class) {
    from(rootProject.file("LICENSE")) {
        into("licenses")
        rename { "PressShelf-AGPL-3.0.txt" }
    }
    into(layout.buildDirectory.dir("generated/licenseResources"))
}

kotlin {
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    android {
        namespace = "org.wd_fz.pressshelf.shared"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = 26
        withDeviceTestBuilder { sourceSetTreeName = "test" }.configure {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    sourceSets {
        androidMain.dependencies { implementation("androidx.core:core-ktx:1.18.0") }
        commonMain { resources.srcDir(licenseResources) }
        commonMain.dependencies {
            implementation("org.jetbrains.compose.runtime:runtime:1.13.0")
            implementation("org.jetbrains.compose.foundation:foundation:1.13.0")
            implementation("org.jetbrains.compose.ui:ui:1.13.0")
            val miuix = "0.9.5-rc06"
            for (module in listOf("ui", "preference", "icons-symbol", "blur", "glass")) {
                implementation("top.yukonga.miuix.kmp:miuix-$module:$miuix")
            }
            implementation("com.materialkolor:material-color-utilities:6.1.0")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
            implementation("androidx.sqlite:sqlite-bundled:2.6.2")
            implementation("io.ktor:ktor-client-core:3.4.3")
        }
        // Both targets provide java.time, SAX, ZIP and the OkHttp engine.
        listOf(androidMain.get(), jvmMain.get()).forEach {
            it.kotlin.srcDir("src/jvmSharedMain/kotlin")
            it.dependencies {
                implementation("io.ktor:ktor-client-okhttp:3.4.3")
                implementation("org.jsoup:jsoup:1.22.2")
            }
        }
        listOf(jvmTest.get(), getByName("androidDeviceTest")).forEach {
            it.kotlin.srcDir("src/jvmSharedTest/kotlin")
        }
        getByName("androidDeviceTest").dependencies {
            implementation("androidx.test:runner:1.7.0")
            implementation("androidx.test.ext:junit:1.3.0")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
            implementation("io.ktor:ktor-client-mock:3.4.3")
        }
    }
}

// Deliberately separate from offline tests. Never run during app startup or search.
tasks.register<JavaExec>("preflight") {
    group = "verification"
    description = "Check publisher feeds, two original links each and fifteen teaching queries"
    val test = kotlin.targets.getByName("jvm").compilations.getByName("test")
    dependsOn("jvmTestClasses")
    classpath = files(test.output.allOutputs, test.runtimeDependencyFiles)
    mainClass.set("org.wd_fz.pressshelf.PreflightKt")
    val extended = providers.gradleProperty("extendedFeeds").orNull == "true"
    val all = providers.gradleProperty("allFeeds").orNull == "true"
    val report = when {
        all -> "preflight-all.md"
        extended -> "preflight-extended.md"
        else -> "preflight.md"
    }
    args(layout.buildDirectory.file("reports/$report").get().asFile.absolutePath)
    if (all) args("--all") else if (extended) args("--extended")
}

tasks.register<JavaExec>("archiveCheck") {
    group = "verification"
    description = "Opt-in network audit of ranked live search results and their article text"
    val test = kotlin.targets.getByName("jvm").compilations.getByName("test")
    dependsOn("jvmTestClasses")
    classpath = files(test.output.allOutputs, test.runtimeDependencyFiles)
    mainClass.set("org.wd_fz.pressshelf.ArchiveCheckKt")
    if (providers.gradleProperty("allFeeds").orNull == "true") args("--catalog")
}
