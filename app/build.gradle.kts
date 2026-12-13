import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.aboutlibraries)
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

/** The Rusty source the bundled patcher was built from, for the logs. CI passes it. */
val patcherRef = providers.gradleProperty("patcherRef").orNull.orEmpty().ifBlank { "unknown" }

android {
    namespace = "dev.dariussbezy.rusty.manager"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.dariussbezy.rusty.manager"
        minSdk = 28
        targetSdk = 34
        versionName = version.toString()
        versionCode = versionName!!.removePrefix("v").substringBefore("-").split(".").map { it.toInt() }
            .let { (major, minor, patch) -> major * 10000 + minor * 100 + patch }

        buildConfigField("String", "MOD_NAME", "\"Rusty\"")
        buildConfigField("String", "REPO", "\"Rusty-Discord/Rusty\"")
        buildConfigField("String", "MANAGER_REPO", "\"Rusty-Discord/rusty-manager\"")
        buildConfigField("String", "ORG_LINK", "\"https://github.com/Rusty-Discord\"")
        buildConfigField("String", "MODDED_APP_PACKAGE_NAME", "\"com.discord\"")
        buildConfigField("String", "PATCHER_REF", "\"$patcherRef\"")

        buildConfigField("String", "GIT_BRANCH", "\"${getCurrentBranch()}\"")
        buildConfigField("String", "GIT_COMMIT", "\"${getLatestCommit()}\"")
        buildConfigField("boolean", "GIT_LOCAL_COMMITS", "${hasLocalCommits()}")
        buildConfigField("boolean", "GIT_LOCAL_CHANGES", "${hasLocalChanges()}")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        // Rusty only ships an arm64 Android loader, and the bundled patcher is built for it.
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    buildTypes {
        release {
            isCrunchPngs = true
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )

            val keystoreFile = file("keystore.jks")
            signingConfig = if (keystoreFile.exists()) {
                 signingConfigs.create("release") {
                    storeFile = keystoreFile
                    storePassword = System.getenv("KEYSTORE_PASSWORD")
                    keyAlias = System.getenv("KEYSTORE_ENTRY_ALIAS")
                    keyPassword = System.getenv("KEYSTORE_ENTRY_PASSWORD")
                }
            } else signingConfigs["debug"]
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidComponents {
        onVariants(selector().withBuildType("release")) {
            it.packaging.resources.excludes.apply {
                // Debug metadata
                add("/**/*.version")
                add("/kotlin-tooling-metadata.json")
                // Kotlin debugging (https://github.com/Kotlin/kotlinx.coroutines/issues/2274)
                add("/DebugProbesKt.bin")
            }
        }
    }

    packaging {
        // The patcher is an executable shipped as lib*.so, which Android only runs from the
        // extracted native library directory.
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            // Reflection symbol list (https://stackoverflow.com/a/41073782/13964629)
            excludes += "/**/*.kotlin_builtins"
        }
    }

}

base {
    archivesName = "${rootProject.name}-$version"
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

composeCompiler {
    reportsDestination = layout.buildDirectory.dir("report")
}

dependencies {
    implementation(platform(libs.compose.bom))

    implementation(libs.bundles.accompanist)
    implementation(libs.bundles.androidx)
    implementation(libs.bundles.coil)
    implementation(libs.bundles.compose)
    implementation(libs.bundles.koin)
    implementation(libs.bundles.ktor)
    implementation(libs.bundles.shizuku)
    implementation(libs.bundles.voyager)

    implementation(libs.aboutlibraries.core)
    implementation(libs.kotlinx.datetime)
    implementation(libs.kotlinx.collections)

    testImplementation(libs.junit)
}

fun getCurrentBranch(): String? =
    exec("git", "symbolic-ref", "--short", "HEAD")

fun getLatestCommit(): String? =
    exec("git", "rev-parse", "--short", "HEAD")

fun hasLocalCommits(): Boolean {
    val branch = getCurrentBranch() ?: return false
    return exec("git", "log", "origin/$branch..HEAD")?.isNotBlank() ?: false
}

fun hasLocalChanges(): Boolean =
    exec("git", "status", "-s")?.isNotEmpty() ?: false

fun exec(vararg command: String): String? {
    return try {
        val result = providers.exec {
            commandLine = command.toList()
            isIgnoreExitValue = true
        }
        val errout = result.standardError.asText.get()

        if (errout.isNotEmpty())
            throw Error(errout)

        result.standardOutput.asText.get().trim()
    } catch (e: Throwable) {
        e.printStackTrace()
        null
    }
}
