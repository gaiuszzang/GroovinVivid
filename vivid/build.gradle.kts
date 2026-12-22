import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.targets.js.testing.KotlinJsTest
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.maven.publish)
}

kotlin {
    explicitApi()
    jvmToolchain(21)

    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    android {
        namespace = "io.groovin.vivid"
        compileSdk {
            version = release(37) { minorApiLevel = 2 }
        }
        minSdk = 24
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
        withHostTest {}
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }

    iosArm64()
    iosSimulatorArm64()

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
        // Required so Compose UI tests on wasmJs can load the Skiko runtime (CMP-4906).
        binaries.executable()
    }

    applyDefaultHierarchyTemplate()

    sourceSets {
        // iOS, Desktop and Web all render through Skia (skiko) and share one effect backend.
        val skikoMain by creating {
            dependsOn(commonMain.get())
        }
        iosMain.get().dependsOn(skikoMain)
        named("desktopMain").get().dependsOn(skikoMain)
        wasmJsMain.get().dependsOn(skikoMain)

        commonMain.dependencies {
            api(libs.compose.runtime)
            api(libs.compose.ui)
            api(libs.compose.foundation)
        }
        androidMain.dependencies {
            implementation(libs.androidx.compose.ui)
            implementation(libs.androidx.compose.foundation)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        named("desktopTest").dependencies {
            implementation(compose.desktop.currentOs)
        }
    }
}

tasks.withType<KotlinJsTest>().configureEach {
    enabled = providers.gradleProperty("vivid.enableWebTests").isPresent
}
tasks.withType<KotlinNativeSimulatorTest>().configureEach {
    enabled = providers.gradleProperty("vivid.enableIosTests").isPresent
}

mavenPublishing {
    publishToMavenCentral()
    signAllPublications()

    // Coordinates are read automatically from GROUP / POM_ARTIFACT_ID / VERSION_NAME in gradle.properties.

    pom {
        name.set("Vivid")
        description.set("Backdrop blur and liquid glass effects for Compose Multiplatform")
        url.set("https://github.com/gaiuszzang/GroovinVivid")
        licenses {
            license {
                name.set("Apache License 2.0")
                url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
            }
        }
        developers {
            developer {
                id.set("gaiuszzang")
                name.set("gaiuszzang")
                url.set("https://github.com/gaiuszzang")
            }
        }
        scm {
            url.set("https://github.com/gaiuszzang/GroovinVivid")
            connection.set("scm:git:git://github.com/gaiuszzang/GroovinVivid.git")
            developerConnection.set("scm:git:ssh://git@github.com/gaiuszzang/GroovinVivid.git")
        }
    }
}
