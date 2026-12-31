import com.android.build.api.artifact.SingleArtifact
import javax.inject.Inject
import org.gradle.process.ExecOperations

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.spendember.app"
    compileSdk = 36
    // Builds native/speech.
    ndkVersion = "28.2.13676358"

    defaultConfig {
        applicationId = "com.spendember.app"
        minSdk = 31
        targetSdk = 36
        // The release workflow sets both, so that every release can update the last one.
        versionCode = System.getenv("MT_VERSION_CODE")?.toInt() ?: 1
        versionName = System.getenv("MT_VERSION_NAME") ?: "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // Only set where the key is available. Without it the release APK is left unsigned.
        System.getenv("MT_KEYSTORE_FILE")?.let { path ->
            create("release") {
                storeFile = file(path)
                storePassword = System.getenv("MT_KEYSTORE_PASSWORD")
                keyAlias = "moneytrail"
                keyPassword = System.getenv("MT_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // A separate app, so test builds and test runs never touch the real ledger.
            applicationIdSuffix = ".debug"
        }
        release {
            signingConfig = signingConfigs.findByName("release")
        }
    }

    splits {
        // A release has one APK for each kind of processor. Installed apps look for them, see Releases.kt.
        // Off by default, so that local builds still run on emulators.
        abi {
            isEnable = providers.gradleProperty("splitApks").isPresent
            reset()
            include("arm64-v8a", "armeabi-v7a")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets {
        // Lets migration tests read the exported database schemas.
        getByName("androidTest").assets.directories.add("$projectDir/schemas")
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

/** Fails the build if the app could talk to anything but the AI providers and where updates and the speech model come from. */
abstract class CheckNetworkTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mergedManifest: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val networkConfig: RegularFileProperty

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun check() {
        val manifest = mergedManifest.get().asFile.readText()
        val config = networkConfig.get().asFile.readText().replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")
        val domains = Regex("<domain [^>]*>([^<]*)</domain>").findAll(config).map { it.groupValues[1].trim() }.toList()
        val allowed = listOf(
            "api.sarvam.ai", "api.openai.com", "generativelanguage.googleapis.com", "api.anthropic.com", "api.groq.com",
            "openrouter.ai", "api.github.com", "huggingface.co", "hf.co",
        )
        val problem = when {
            "android:networkSecurityConfig=\"@xml/network_security_config\"" !in manifest ->
                "The manifest does not use network_security_config."
            "usesCleartextTraffic=\"true\"" in manifest || "cleartextTrafficPermitted=\"true\"" in config ->
                "Unencrypted connections are allowed."
            domains != allowed -> "Allowed addresses are $domains, not $allowed."
            !Regex("<base-config[^>]*>\\s*<trust-anchors\\s*/>\\s*</base-config>").containsMatchIn(config) ->
                "Other addresses are trusted: base-config must have an empty trust-anchors."
            "debug-overrides" in config -> "debug-overrides would trust other addresses."
            else -> null
        }
        if (problem != null) throw GradleException("$problem Spendember may only talk to the AI providers, GitHub and Hugging Face.")
        report.get().asFile.writeText("ok\n")
    }
}

/** Builds native/speech, the bridge to the speech model on the phone. Needs Rust, see docs/DEVELOPERS.md. */
abstract class BuildSpeechTask @Inject constructor(private val exec: ExecOperations) : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:Input
    abstract val abis: ListProperty<String>

    @get:Input
    abstract val ndkVersion: Property<String>

    @get:Internal
    abstract val ndk: DirectoryProperty

    @get:Internal
    abstract val crate: DirectoryProperty

    @get:Internal
    abstract val work: DirectoryProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    /** Rust's name for a processor, and the start of the name of its compiler in the NDK. */
    private val targets = mapOf(
        "arm64-v8a" to ("aarch64-linux-android" to "aarch64-linux-android"),
        // With NEON, which the model needs and every phone with Android 12 has.
        "armeabi-v7a" to ("thumbv7neon-linux-androideabi" to "armv7a-linux-androideabi"),
        "x86_64" to ("x86_64-linux-android" to "x86_64-linux-android"),
    )

    @TaskAction
    fun build() {
        val windows = System.getProperty("os.name").startsWith("Windows")
        val tools = ndk.get().dir("toolchains/llvm/prebuilt").asFile.listFiles()!!.first { it.isDirectory }.resolve("bin")
        val wanted = abis.get().map { it to targets.getValue(it) }
        exec.exec {
            workingDir(crate.get().asFile)
            commandLine(listOf("cargo", "build", "--release", "--locked", "--quiet", "--target-dir", work.get().asFile.path) + wanted.flatMap { listOf("--target", it.second.first) })
            wanted.forEach { (_, target) ->
                val key = "CARGO_TARGET_" + target.first.uppercase().replace('-', '_')
                environment("${key}_LINKER", tools.resolve("${target.second}31-clang" + if (windows) ".cmd" else "").path)
            }
        }
        output.get().asFile.deleteRecursively()
        wanted.forEach { (abi, target) ->
            work.get().asFile.resolve("${target.first}/release/libspeech.so").copyTo(output.get().asFile.resolve("$abi/libspeech.so"))
        }
    }
}

androidComponents {
    onVariants { variant ->
        val name = variant.name.replaceFirstChar { it.uppercase() }
        val speech = tasks.register<BuildSpeechTask>("build${name}Speech") {
            val native = rootProject.layout.projectDirectory.dir("native")
            sources.from(fileTree(native) { exclude("**/target/**", "**/*.md") })
            // Only emulators need x86_64.
            abis.set(listOf("arm64-v8a", "armeabi-v7a") + if (variant.buildType == "debug") listOf("x86_64") else emptyList())
            ndkVersion.set(android.ndkVersion)
            ndk.set(sdkComponents.ndkDirectory)
            crate.set(native.dir("speech"))
            work.set(layout.buildDirectory.dir("speech"))
        }
        variant.sources.jniLibs?.addGeneratedSourceDirectory(speech, BuildSpeechTask::output)
        val check = tasks.register<CheckNetworkTask>("check${name}Network") {
            mergedManifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
            networkConfig.set(layout.projectDirectory.file("src/main/res/xml/network_security_config.xml"))
            report.set(layout.buildDirectory.file("reports/network/${variant.name}.txt"))
        }
        tasks.matching { it.name == "assemble$name" || it.name == "install$name" }
            .configureEach { dependsOn(check) }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.androidx.sqlite)
    implementation(libs.sqlcipher)
    implementation(libs.glance.appwidget)
    implementation(libs.work.runtime)
    implementation(libs.coroutines.android)
    debugImplementation(libs.compose.ui.tooling)
    // Room's migration tests need at least this version, and run with the libraries of the debug app.
    debugImplementation(libs.serialization.core)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.coroutines.test)
    androidTestImplementation(libs.room.testing)
}
