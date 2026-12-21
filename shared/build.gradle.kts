import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("multiplatform")
    kotlin("plugin.compose")
    kotlin("plugin.serialization")
    id("org.jetbrains.compose")
    id("com.android.kotlin.multiplatform.library")
}

kotlin {
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    androidLibrary {
        namespace = "org.pressshelf.shared"
        compileSdk = 36
        minSdk = 26
        withDeviceTestBuilder { sourceSetTreeName = "test" }.configure {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    sourceSets {
        commonMain.dependencies {
            implementation("org.jetbrains.compose.runtime:runtime:1.10.3")
            implementation("org.jetbrains.compose.foundation:foundation:1.10.3")
            implementation("org.jetbrains.compose.ui:ui:1.10.3")
            implementation("top.yukonga.miuix.kmp:miuix:0.8.8")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.10.0")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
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
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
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
    mainClass.set("org.pressshelf.PreflightKt")
    val extended = providers.gradleProperty("extendedFeeds").orNull == "true"
    val report = if (extended) "preflight-extended.md" else "preflight.md"
    args(layout.buildDirectory.file("reports/$report").get().asFile.absolutePath)
    if (extended) args("--extended")
}
