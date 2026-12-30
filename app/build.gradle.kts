import java.util.zip.ZipFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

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
// Ambas variantes exportan el mismo esquema versionado: evitar lectura/escritura simultánea al cambiarlo.
tasks.matching { it.name == "kspReleaseKotlin" }.configureEach { mustRunAfter("kspDebugKotlin") }

// Verificación estática del artefacto real; no instala ni ejecuta la aplicación.
tasks.register("verifyReleasePocIsolation") {
    dependsOn("assembleRelease")
    val apkDirectory = layout.buildDirectory.dir("outputs/apk/release")
    val aapt2File = androidComponents.sdkComponents.aapt2
    inputs.dir(apkDirectory)
    doLast {
        val apks = apkDirectory.get().asFile.listFiles()?.filter { it.extension == "apk" }.orEmpty()
        check(apks.isNotEmpty()) { "Release APK missing" }
        val forbidden = listOf(
            "com/dmc/stickersfaciles/feature/whatsapp/lab/",
            "com.dmc.stickersfaciles.feature.whatsapp.lab.",
            ".poc.stickers", ".permission.POC_WRITE", "lab_",
            "WhatsAppLabActivity", "PocStickerProvider",
            "com/dmc/stickersfaciles/feature/editor/experimental/",
            "seg_open", "BackgroundExperimentViewModel",
            "com/dmc/stickersfaciles/feature/editor/animation/lab/",
            "AnimationLabViewModel", "animlab_",
            "com/dmc/stickersfaciles/feature/editor/audio/lab/",
            ".poc.sounds", "SoundPocProvider", "AudioLabViewModel", "audiopoc_"
        )
        apks.forEach { apk ->
            val process = ProcessBuilder(aapt2File.get().executable.get().asFile.absolutePath, "dump", "xmltree", apk.absolutePath, "--file", "AndroidManifest.xml")
                .redirectErrorStream(true).start()
            val manifest = process.inputStream.bufferedReader().use { it.readText() }
            check(process.waitFor() == 0) { "Unable to decode release manifest" }
            val provider = manifest.split("E: provider").drop(1).map { it.substringBefore("E:") }
                .single { it.contains("ProductionStickerProvider") }
            listOf("com.dmc.stickersfaciles.stickers", "com.whatsapp.sticker.READ", "com.dmc.stickersfaciles.permission.EXPORT_WRITE").forEach {
                check(provider.contains(it)) { "Production provider contract missing: $it" }
            }
            listOf("enabled", "exported").forEach {
                check(provider.lineSequence().any { line -> line.contains(":$it(") && line.trim().endsWith("=true") }) { "Production provider must be enabled/exported" }
            }
            check(provider.lineSequence().any { it.contains(":grantUriPermissions(") && it.trim().endsWith("=false") }) { "Production provider must not grant URIs" }
            check(!manifest.contains("QUERY_ALL_PACKAGES"))
            check(!manifest.contains("MANAGE_EXTERNAL_STORAGE") && !manifest.contains("WRITE_EXTERNAL_STORAGE"))
            val share = manifest.substringAfter("com.dmc.stickersfaciles.feature.whatsapp.ShareImportActivity", "")
                .substringBefore("E: activity")
            check(share.isNotEmpty()) { "Production file intake missing" }
            check(share.contains("android.intent.action.SEND") && share.contains("android.intent.action.SEND_MULTIPLE"))
            check(!share.contains("android.intent.action.VIEW") && !share.contains("text/plain") && !share.contains("*/*"))
            listOf("READ_MEDIA_IMAGES", "READ_MEDIA_VISUAL_USER_SELECTED", "READ_EXTERNAL_STORAGE").forEach {
                check(manifest.contains("android.permission.$it")) { "Contextual image permission missing: $it" }
            }
            check(manifest.contains("android.permission.RECORD_AUDIO")) { "Production recording permission missing" }
            ZipFile(apk).use { zip ->
                val models = zip.entries().asSequence().filter { it.name.endsWith(".tflite") || it.name.endsWith(".onnx") }.toList()
                check(models.map { it.name } == listOf("assets/segmentation/u2netp.tflite")) { "Unexpected production model" }
                val model = models.single()
                check(model.size == 4_575_464L)
                val modelHash = MessageDigest.getInstance("SHA-256").digest(zip.getInputStream(model).use { it.readBytes() })
                    .joinToString("") { "%02x".format(it) }
                check(modelHash == "558136589a47e97f53944ac3f65ba56f4efb5f6bae8e92b573e7c463d20fdb58")
                val approvedAssets = setOf("u2netp.tflite", "model.properties", "LICENSE-U2NETP.txt", "NOTICE.txt")
                check(zip.entries().asSequence().filter { it.name.startsWith("assets/segmentation/") && !it.isDirectory }
                    .all { it.name.removePrefix("assets/segmentation/") in approvedAssets })
                check(zip.getEntry("assets/segmentation/LICENSE-U2NETP.txt") != null && zip.getEntry("assets/segmentation/NOTICE.txt") != null)
                val native = mapOf(
                    "lib/arm64-v8a/libLiteRt.so" to 5_104_832L,
                    "lib/x86_64/libLiteRt.so" to 6_918_696L,
                    "lib/arm64-v8a/libLiteRtOpenClAccelerator.so" to 2_675_520L,
                    "lib/x86_64/libLiteRtOpenClAccelerator.so" to 3_308_656L)
                val runtime = zip.entries().asSequence().filter { it.name.startsWith("lib/") && (it.name.contains("litert",true) || it.name.contains("tensorflowlite",true)) }.toList()
                check(runtime.map { it.name }.toSet() == native.keys && runtime.all { it.size == native[it.name] }) { "Unexpected production runtime/ABI" }
                check(zip.entries().asSequence().none { it.name.startsWith("assets/animation_poc/") || it.name.startsWith("assets/audio_poc/") || it.name.contains("corpus",true) }) { "Experimental fixture leaked into release" }
                var opusFinalizerPresent = false
                zip.entries().asSequence().filter {
                    it.name == "AndroidManifest.xml" || it.name == "resources.arsc" || it.name.matches(Regex("classes[0-9]*\\.dex"))
                }.forEach { entry ->
                    val bytes = zip.getInputStream(entry).use { it.readBytes() }
                    val text = String(bytes, Charsets.ISO_8859_1)
                    val utf16 = String(bytes, Charsets.UTF_16LE)
                    if (entry.name.endsWith(".dex") && text.contains("finishNativeOpus")) opusFinalizerPresent = true
                    forbidden.forEach { token ->
                        check(!text.contains(token) && !utf16.contains(token)) { "Experimental content in release: ${entry.name}: $token" }
                    }
                }
                check(opusFinalizerPresent) { "Production Opus finalizer missing from release APK" }
            }
        }
        logger.lifecycle("Release POC isolation verified; production provider, Opus finalizer and permissions verified.")
    }
}

// Explicit host POC-02 only; official libwebp utilities stay under build, never in an APK.
tasks.register<JavaExec>("evaluateAnimatedWebp") {
    notCompatibleWithConfigurationCache("Explicit local technical POC-02.")
    dependsOn("compileDebugJavaWithJavac")
    workingDir(rootProject.projectDir)
    classpath = files(tasks.named<JavaCompile>("compileDebugJavaWithJavac").flatMap { it.destinationDirectory })
    mainClass.set(rootProject.file("tools/animation/RunAnimationEvaluation.java").absolutePath)
    val captured = ByteArrayOutputStream()
    standardOutput = captured; errorOutput = captured; isIgnoreExitValue = true
    doLast {
        val message = captured.toString(Charsets.UTF_8)
        logger.lifecycle(message.take(12000))
        check(executionResult.get().exitValue == 0) { message.takeLast(12000) }
    }
}

// Reports are separate per phase; historic 5A evidence is not overwritten by a 5B report.
fun registerAnimationReport(taskName: String, phase: String, evidencePath: String, pocAssets: String = "assets/animation_poc/") {
tasks.register(taskName) {
    notCompatibleWithConfigurationCache("Explicit animation artifact evidence.")
    mustRunAfter("assembleDebug", "testDebugUnitTest", "assembleDebugAndroidTest", "verifyReleasePocIsolation", "lintDebug")
    doLast {
        val generated = layout.buildDirectory.get().asFile
        val lines = mutableListOf("phase=$phase", "android.codec_tests=COMPILED_NOT_EXECUTED")
        for (variant in listOf("debug", "release")) {
            val apks = generated.resolve("outputs/apk/" + variant).listFiles().orEmpty().filter { it.extension == "apk" }
            check(apks.isNotEmpty())
            apks.forEach { apk ->
                lines += "APK " + variant + " bytes=" + apk.length()
                ZipFile(apk).use { zip ->
                    lines += "ABI " + variant + "=" + zip.entries().asSequence()
                        .filter { it.name.startsWith("lib/") && it.name.endsWith(".so") }
                        .map { it.name.split("/")[1] }.distinct().sorted().joinToString(",")
                    lines += "POC_ASSETS " + variant + "=" + zip.entries().asSequence()
                        .filter { it.name.startsWith(pocAssets) }.sumOf { it.size }
                    lines += "GIF_LICENSE " + variant + "=" + (zip.getEntry("assets/licenses/gifdecoder-MIT.txt") != null)
                }
            }
        }
        configurations.getByName("debugRuntimeClasspath").resolvedConfiguration.resolvedArtifacts
            .filter { it.moduleVersion.id.group == "com.github.bumptech.glide" }.forEach {
                lines += "DEPENDENCY " + it.moduleVersion.id + " bytes=" + it.file.length() +
                    " sha256=" + MessageDigest.getInstance("SHA-256").digest(it.file.readBytes()).joinToString("") { b -> "%02x".format(b) }
                ZipFile(it.file).use { zip ->
                    lines += "DEPENDENCY_NATIVE_ENTRIES=" + zip.entries().asSequence().count { e -> e.name.endsWith(".so") }
                    zip.getEntry("classes.jar")?.let { entry -> lines += "GIF_CLASSES_JAR bytes=" + entry.size }
                }
            }
        val tests = generated.resolve("test-results/testDebugUnitTest").listFiles().orEmpty().filter { it.extension == "xml" }
        fun total(attribute: String) = tests.sumOf { file ->
            Regex(attribute + "=" + '"' + "([0-9]+)" + '"').find(file.readText())?.groupValues?.get(1)?.toInt() ?: 0
        }
        lines += "JVM tests=" + total("tests") + " failures=" + total("failures") + " errors=" + total("errors") + " skipped=" + total("skipped")
        val lint = generated.resolve("intermediates/lint_intermediate_text_report/debug/lintReportDebug/lint-results-debug.txt").readText()
        lines += "LINT " + Regex("[0-9]+ errors?, [0-9]+ warnings?").findAll(lint).lastOrNull()?.value
        lines += lint.lineSequence().filter { it.contains("Warning:") && (it.contains("animation", true) || it.contains("AnimationLab", true) || (phase == "6A" && it.contains("audio", true))) }.toList()
        val text = lines.joinToString("\n") + "\n"
        rootProject.file(evidencePath).writeText(text)
        logger.lifecycle(text)
    }
}

}
registerAnimationReport("reportAnimationVerification", "5A", "tools/animation/verification-evidence.txt")
registerAnimationReport("reportAnimatedEditorVerification", "5B", "tools/animation/phase-5b-verification.txt")
registerAnimationReport("reportAudioVerification", "6A", "tools/audio/phase-6a-verification.txt", "assets/audio_poc/")
registerAnimationReport("reportSoundEditorVerification", "6B", "tools/audio/phase-6b-verification.txt", "assets/audio_poc/")
registerAnimationReport("reportSoundExportVerification", "6C.1", "tools/audio/phase-6c1-verification.txt", "assets/audio_poc/")
registerAnimationReport("reportBackgroundRemovalVerification", "6C.2", "tools/segmentation/phase-6c2-verification.txt", "assets/audio_poc/")
registerAnimationReport("reportExportAuditVerification", "6C.3", "tools/animation/phase-6c3-verification.txt", "assets/audio_poc/")
registerAnimationReport("reportSourceImportVerification", "6C.4", "tools/phase-6c4-verification.txt", "assets/audio_poc/")
registerAnimationReport("reportTrashVerification", "7A", "tools/phase-7a-verification.txt", "assets/audio_poc/")
registerAnimationReport("reportStorageVerification", "7C", "tools/phase-7c-verification.txt", "assets/audio_poc/")

tasks.register<JavaExec>("evaluateExportWebp") {
    notCompatibleWithConfigurationCache("Explicit bounded export RIFF/libwebp evaluation.")
    dependsOn("compileDebugJavaWithJavac")
    workingDir(rootProject.projectDir)
    classpath=files(tasks.named<JavaCompile>("compileDebugJavaWithJavac").flatMap { it.destinationDirectory })
    mainClass.set(rootProject.file("tools/animation/RunExportEvaluation.java").absolutePath)
    val captured=ByteArrayOutputStream()
    standardOutput=captured;errorOutput=captured;isIgnoreExitValue=true
    doLast {
        val message=captured.toString(Charsets.UTF_8)
        logger.lifecycle(message.takeLast(12000))
        check(executionResult.get().exitValue==0) { message.takeLast(12000) }
    }
}

tasks.register("reportProductionSegmentationArtifacts") {
    notCompatibleWithConfigurationCache("Explicit production model artifact evidence.")
    mustRunAfter("assembleDebug", "verifyReleasePocIsolation")
    doLast {
        val lines = mutableListOf(
            "phase=6C.2", "runtime=com.google.ai.edge.litert:litert:2.1.0; bundled CPU; 2 threads",
            "android.inference=NOT_EXECUTED", "android.quality=NOT_MEASURED", "android.ram=NOT_MEASURED",
            "animated.status=EXPERIMENTAL; per-source-frame inference; quality pending",
            "segmentation.budget=120 selected source frames; 16 MiB mask resources",
            "baseline.phase=6C.1; baseline.debug.bytes=64695750; baseline.release.bytes=6198482"
        )
        for (variant in listOf("debug", "release")) {
            val apks = layout.buildDirectory.get().asFile.resolve("outputs/apk/$variant").listFiles().orEmpty().filter { it.extension == "apk" }
            check(apks.size == 1)
            val apk = apks.single()
            val baseline = if (variant == "debug") 64695750L else 6198482L
            lines += "APK $variant bytes=" + apk.length() + " deltaFrom6C1=" + (apk.length() - baseline)
            ZipFile(apk).use { zip ->
                val model = requireNotNull(zip.getEntry("assets/segmentation/u2netp.tflite"))
                val hash = zip.getInputStream(model).use { input ->
                    MessageDigest.getInstance("SHA-256").digest(input.readBytes()).joinToString("") { "%02x".format(it) }
                }
                check(model.size == 4575464L && hash == "558136589a47e97f53944ac3f65ba56f4efb5f6bae8e92b573e7c463d20fdb58")
                lines += "MODEL $variant bytes=" + model.size + " compressedBytes=" + model.compressedSize + " sha256=" + hash
                var nativeBytes = 0L
                zip.entries().asSequence().filter { it.name.startsWith("lib/") && it.name.contains("LiteRt", true) && it.name.endsWith(".so") }.sortedBy { it.name }.forEach {
                    nativeBytes += it.size
                    lines += "NATIVE $variant " + it.name + " bytes=" + it.size + " compressedBytes=" + it.compressedSize
                }
                lines += "NATIVE_TOTAL $variant bytes=" + nativeBytes + "; OpenCL packaged but not used"
            }
        }
        val report = lines.joinToString("\n", postfix="\n")
        rootProject.file("tools/segmentation/phase-6c2-artifacts.txt").writeText(report)
        logger.lifecycle(report)
    }
}

// Host-only technical POC-04: no binaries, fixtures or extra dependencies enter Android variants.
tasks.register<JavaExec>("evaluateStickerAudio") {
    notCompatibleWithConfigurationCache("Explicit bounded host audio evaluation.")
    dependsOn("compileDebugKotlin")
    workingDir(rootProject.projectDir)
    classpath = files(layout.buildDirectory.dir("intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes")) +
        configurations.getByName("debugRuntimeClasspath").filter { it.extension == "jar" }
    mainClass.set(rootProject.file("tools/audio/RunAudioEvaluation.java").absolutePath)
    val captured = ByteArrayOutputStream()
    standardOutput = captured; errorOutput = captured; isIgnoreExitValue = true
    doLast {
        val message = captured.toString(Charsets.UTF_8)
        logger.lifecycle(message.takeLast(12000))
        check(executionResult.get().exitValue == 0) { message.takeLast(12000) }
    }
}

// Explicit, offline, host-only regression for native Ogg EOS finalization; never runs on a device.
tasks.register<JavaExec>("evaluateOpusFinalization") {
    notCompatibleWithConfigurationCache("Explicit bounded host Ogg finalization evaluation.")
    dependsOn("compileDebugKotlin")
    workingDir(rootProject.projectDir)
    classpath = files(layout.buildDirectory.dir("intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes")) +
        configurations.getByName("debugRuntimeClasspath").filter { it.extension == "jar" }
    mainClass.set(rootProject.file("tools/audio/RunOpusFinalizationEvaluation.java").absolutePath)
}

// Explicit report: never resolves or executes the desktop ONNX evaluation.
tasks.register("reportDebugSegmentationVerification") {
    notCompatibleWithConfigurationCache("Explicit artifact evidence report.")
    val generated = layout.buildDirectory.get().asFile
    val evidence = rootProject.file("tools/segmentation/android-experiment-final-verification.txt")
    doLast {
        val lines = mutableListOf("runtime=LiteRT 2.1.0 bundled CPU debug-only", "android.inference=NOT_EXECUTED; physical validation pending")
        for (variant in listOf("debug", "release")) {
            val apks = generated.resolve("outputs/apk/" + variant).listFiles().orEmpty().filter { it.extension == "apk" }
            check(apks.isNotEmpty())
            apks.forEach { apk ->
                lines += "APK " + variant + " bytes=" + apk.length()
                ZipFile(apk).use { zip ->
                    val model = zip.getEntry("assets/segmentation/u2netp.tflite")
                    if (variant == "debug") {
                        check(model != null)
                        val bytes = zip.getInputStream(model).use { it.readBytes() }
                        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                        check(hash == "558136589a47e97f53944ac3f65ba56f4efb5f6bae8e92b573e7c463d20fdb58")
                        lines += "PACKAGED_MODEL bytes=" + model.size + " compressedBytes=" + model.compressedSize + " sha256=" + hash
                    } else check(model == null)
                    zip.entries().asSequence().filter {
                        it.name.startsWith("lib/") && (it.name.contains("LiteRt", true) || it.name.contains("tensorflowlite", true))
                    }.forEach { lines += "NATIVE " + variant + " " + it.name + " bytes=" + it.size + " compressedBytes=" + it.compressedSize }
                }
            }
        }
        val tests = generated.resolve("test-results/testDebugUnitTest").listFiles().orEmpty().filter { it.extension == "xml" }
        fun total(attribute: String) = tests.sumOf { file ->
            Regex(attribute + "=" + '"' + "([0-9]+)" + '"').find(file.readText())?.groupValues?.get(1)?.toInt() ?: 0
        }
        lines += "JVM tests=" + total("tests") + " failures=" + total("failures") + " errors=" + total("errors") + " skipped=" + total("skipped")
        val lint = generated.resolve("intermediates/lint_intermediate_text_report/debug/lintReportDebug/lint-results-debug.txt").readText()
        lines += "LINT " + Regex("[0-9]+ errors?, [0-9]+ warnings?").findAll(lint).lastOrNull()?.value
        lines += "EDITOR_OR_DEPENDENCY_WARNINGS"
        lines += lint.lineSequence().filter { it.contains("Warning:") && (
            it.contains("editor", true) || it.contains("segmentation", true) || it.contains("litert", true) ||
                it.contains("build.gradle")) }.toList()
        val text = lines.joinToString("\n") + "\n"
        check(!evidence.exists() || evidence.readText() == text) { "Preserve previous evidence" }
        evidence.writeText(text)
        logger.lifecycle(text)
    }
}

// Explicit evaluation only: generated candidates/corpus stay in build, never release assets.
tasks.register<JavaExec>("prepareSegmentationEvaluation") {
    notCompatibleWithConfigurationCache("Explicit host evaluation captures process output; never runs during app builds.")
    group = "verification"
    description = "Verify a candidate model hash and prepare the licensed Phase 4B corpus; no model adoption."
    workingDir(rootProject.projectDir)
    mainClass.set(rootProject.file("tools/segmentation/PrepareEvaluation.java").absolutePath)
    val evaluationOutput = ByteArrayOutputStream()
    standardOutput = evaluationOutput
    errorOutput = evaluationOutput
    isIgnoreExitValue = true
    doLast {
        val message = evaluationOutput.toString(Charsets.UTF_8)
        val log = layout.buildDirectory.file("phase4b-evaluation/preparation.log").get().asFile
        log.parentFile.mkdirs()
        log.writeText(message)
        logger.lifecycle(message)
        check(executionResult.get().exitValue == 0) { message.takeLast(12000) }
    }
}

// Desktop-only evaluation dependency; it is not on any Android runtime/test classpath.
val segmentationEvaluationRuntime = configurations.create("segmentationEvaluationRuntime") {
    isCanBeConsumed = false
    isCanBeResolved = true
}
dependencies { add(segmentationEvaluationRuntime.name, "com.microsoft.onnxruntime:onnxruntime:1.23.2") }
tasks.register<JavaExec>("evaluateSegmentationModel") {
    notCompatibleWithConfigurationCache("Explicit CPU host gate captures native evaluation output.")
    group = "verification"
    dependsOn("prepareSegmentationEvaluation")
    workingDir(rootProject.projectDir)
    classpath = segmentationEvaluationRuntime
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    mainClass.set(rootProject.file("tools/segmentation/RunOnnxEvaluation.java").absolutePath)
    val evaluationOutput = ByteArrayOutputStream()
    standardOutput = evaluationOutput
    errorOutput = evaluationOutput
    isIgnoreExitValue = true
    doLast {
        val message = evaluationOutput.toString(Charsets.UTF_8)
        logger.lifecycle(message)
        check(executionResult.get().exitValue == 0) { message.takeLast(12000) }
    }
}

// Read only generated outputs; emit a reviewable text record without a corpus or model in Git.
tasks.register("reportPhase4BVerification") {
    notCompatibleWithConfigurationCache("Explicit report of current build/evaluation outputs.")
    group = "verification"
    val generated = layout.buildDirectory.get().asFile
    val evidence = rootProject.file("tools/segmentation/verification-evidence.txt")
    doLast {
        check(!evidence.exists()) { "Preserve existing evidence; archive it explicitly before another report." }
        fun sha(file: File) = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
        val lint = generated.resolve("intermediates/lint_intermediate_text_report/debug/lintReportDebug/lint-results-debug.txt").readText()
        val summary = Regex("[0-9]+ errors?, [0-9]+ warnings?").findAll(lint).lastOrNull()?.value
            ?: error("Lint summary missing")
        val issues = Regex("Warning:[^\\n]*\\[([A-Za-z0-9_]+)]").findAll(lint).groupingBy { it.groupValues[1] }.eachCount()
        val lines = mutableListOf("host.os=" + System.getProperty("os.name"), "host.arch=" + System.getProperty("os.arch"),
            "host.java=" + System.getProperty("java.version"), "lint=" + summary, "lint.warning_types=" + issues)
        segmentationEvaluationRuntime.files.forEach { lines += "HOST_ONLY " + it.name + " bytes=" + it.length() + " sha256=" + sha(it) }
        listOf("u2netp.tflite", "u2netp.onnx").forEach { name ->
            val f = generated.resolve("phase4b-evaluation/candidate/" + name)
            if (f.isFile) lines += "CANDIDATE " + name + " bytes=" + f.length() + " sha256=" + sha(f)
        }
        lines += "corpus.manifest=" + generated.resolve("phase4b-evaluation/corpus.tsv").readLines().size + " lines including header"
        for (variant in listOf("debug", "release")) {
            val apks = generated.resolve("outputs/apk/" + variant).listFiles().orEmpty().filter { it.extension == "apk" }
            check(apks.isNotEmpty()) { "Missing APK " + variant }
            apks.forEach { apk ->
                val entries = ZipFile(apk).use { zip -> zip.entries().asSequence().map { it.name }.filter {
                    it.endsWith(".tflite") || it.endsWith(".onnx") || it.contains("onnxruntime", true) || it.contains("litert", true)
                }.toList() }
                lines += "APK " + variant + " bytes=" + apk.length() + " sha256=" + sha(apk) + " ml_entries=" + entries
            }
        }
        val inference = generated.resolve("phase4b-evaluation/inference.properties")
        lines += if (inference.isFile) "INFERENCE_RECORD=" + inference.readText()
            else "INFERENCE=NO_SUCCESS_RECORDED; inspect the evaluation task failure; no verified tensor outputs"
        evidence.writeText(lines.joinToString("\n") + "\n")
        logger.lifecycle(lines.joinToString("\n"))
    }
}

abstract class DebugSegmentationAssets : DefaultTask() {
    @get:InputFile abstract val preparer: org.gradle.api.file.RegularFileProperty
    @get:OutputDirectory abstract val outputDirectory: org.gradle.api.file.DirectoryProperty
    @get:Internal abstract val projectRoot: org.gradle.api.file.DirectoryProperty
    @get:javax.inject.Inject abstract val processes: org.gradle.process.ExecOperations
    @TaskAction fun prepare() {
        val captured = ByteArrayOutputStream()
        val result = processes.exec {
            commandLine(File(System.getProperty("java.home"), "bin/java"), preparer.get().asFile)
            workingDir(projectRoot.get().asFile)
            standardOutput = captured; errorOutput = captured; isIgnoreExitValue = true
        }
        check(result.exitValue == 0) { captured.toString(Charsets.UTF_8).takeLast(12000) }
    }
}
val prepareSegmentationAssets = tasks.register<DebugSegmentationAssets>("prepareSegmentationAssets") {
    preparer.set(rootProject.layout.projectDirectory.file("tools/segmentation/PrepareDebugModel.java"))
    projectRoot.set(rootProject.layout.projectDirectory)
    outputDirectory.set(layout.buildDirectory.dir("generated/segmentationAssets"))
}
tasks.register("prepareDebugSegmentationAssets") { dependsOn(prepareSegmentationAssets) } // Historical entry point.
androidComponents.onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(prepareSegmentationAssets) { it.outputDirectory }
}

dependencies {
    implementation("com.google.ai.edge.litert:litert:2.1.0")
    implementation(libs.gifdecoder)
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