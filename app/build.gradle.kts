import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.ksp)
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.dmc.stickersfaciles"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.dmc.stickersfaciles"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
    sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

// Verificación estática del artefacto real; no instala ni ejecuta la aplicación.
tasks.register("verifyReleasePocIsolation") {
    dependsOn("assembleRelease")
    val apkDirectory = layout.buildDirectory.dir("outputs/apk/release")
    inputs.dir(apkDirectory)
    doLast {
        val apks = apkDirectory.get().asFile.listFiles()?.filter { it.extension == "apk" }.orEmpty()
        check(apks.isNotEmpty()) { "Release APK missing" }
        val forbidden = listOf(
            "com/dmc/stickersfaciles/feature/whatsapp/lab/",
            "com.dmc.stickersfaciles.feature.whatsapp.lab.",
            ".poc.stickers", ".permission.POC_WRITE", "lab_title",
            "com.whatsapp.intent.action.ENABLE_STICKER_PACK"
        )
        apks.forEach { apk ->
            ZipFile(apk).use { zip ->
                zip.entries().asSequence().filter {
                    it.name == "AndroidManifest.xml" || it.name == "resources.arsc" || it.name.matches(Regex("classes[0-9]*\\.dex"))
                }.forEach { entry ->
                    val bytes = zip.getInputStream(entry).use { it.readBytes() }
                    val text = String(bytes, Charsets.ISO_8859_1)
                    val utf16 = String(bytes, Charsets.UTF_16LE)
                    forbidden.forEach { token ->
                        check(!text.contains(token) && !utf16.contains(token)) { "Experimental content in release: ${entry.name}: $token" }
                    }
                }
            }
        }
        logger.lifecycle("Release POC isolation verified: no laboratory classes, provider, permissions, action or resources.")
    }
}

dependencies {
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    androidTestImplementation(libs.androidx.room.testing)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}