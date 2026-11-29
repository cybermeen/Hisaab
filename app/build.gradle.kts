import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

ksp {
    // Room writes a JSON copy of the database layout here; it is needed later for migrations.
    arg("room.schemaLocation", "$projectDir/schemas")
}

android {
    namespace = "com.example.hisaab"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.hisaab"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // The Groq key for the LLM message reader lives in local.properties (git-ignored), never in the repository:
        //   groq.apiKey=gsk_...
        //   groq.model=openai/gpt-oss-20b   (optional)
        // With no key the app reads messages with the on-phone parser only.
        val local = Properties().apply {
            rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
        }
        fun quoted(value: String) = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        buildConfigField("String", "GROQ_API_KEY", quoted(local.getProperty("groq.apiKey", "").trim()))
        buildConfigField("String", "GROQ_MODEL", quoted(local.getProperty("groq.model", "").trim()))
    }

    // The release key lives outside the repository; keystore.properties (git-ignored) points to it.
    val keystoreFile = rootProject.file("keystore.properties")
    if (keystoreFile.exists()) {
        val keys = Properties().apply { keystoreFile.inputStream().use { load(it) } }
        signingConfigs {
            create("release") {
                storeFile = file(keys.getProperty("storeFile"))
                storePassword = keys.getProperty("storePassword")
                keyAlias = keys.getProperty("keyAlias")
                keyPassword = keys.getProperty("keyPassword")
                // Sign with every scheme so older installers and online checkers can read the signature too.
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            // Shrinking renamed a Kotlin class the app needs at start-up (NoClassDefFoundError on launch), so it stays off.
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.all { test ->
            // The Groq accuracy report (LlmEvalTest) only runs when asked: ./gradlew testDebugUnitTest --tests '*LlmEvalTest*' -PllmEval=true
            listOf("llmEval", "llmModel", "llmOnly").forEach { key ->
                providers.gradleProperty(key).orNull?.let { test.systemProperty(key, it) }
            }
            if (providers.gradleProperty("llmEval").orNull == "true") {
                test.outputs.upToDateWhen { false }
                test.testLogging.showStandardStreams = true
            }
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    // Blurs what is behind the floating controls (also on Android 11 and older).
    implementation(libs.haze)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    implementation(libs.sqlcipher.android)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.biometric)
    // Biometric brings an old fragment that rejects the permission request codes the Activity Result API uses.
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    // Android's own org.json is a stub in local unit tests; this is the real one.
    testImplementation(libs.org.json)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.compose.ui.test.accessibility)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}