import com.android.build.api.artifact.SingleArtifact

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.spendember.app"
    compileSdk = 36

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
        // The on-phone AI library is large, so a release has one APK for each kind of processor.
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

/** Fails the build if the app could talk to anything but the AI providers and the places models and updates come from. */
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
            "openrouter.ai", "huggingface.co", "hf.co", "api.github.com", "github.com",
            "release-assets.githubusercontent.com",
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
        if (problem != null) throw GradleException("$problem Spendember may only talk to the AI providers, Hugging Face and GitHub.")
        report.get().asFile.writeText("ok\n")
    }
}

androidComponents {
    onVariants { variant ->
        val name = variant.name.replaceFirstChar { it.uppercase() }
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
    // Runs the optional language model on the phone itself.
    implementation(libs.litertlm)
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
