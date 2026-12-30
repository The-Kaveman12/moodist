import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val releaseKeystore: String? = System.getenv("MOODIST_KEYSTORE")

android {
    namespace = "io.github.thekaveman12.moodist"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.thekaveman12.moodist"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "1.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("MOODIST_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("MOODIST_KEY_ALIAS")
                keyPassword = System.getenv("MOODIST_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Without a keystore the build is signed with the debug key so it can still be sideloaded.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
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

    androidResources {
        // Sounds are read straight out of the APK, so they must be stored uncompressed.
        noCompress += listOf("mp3", "opus", "wav")
    }

    // One APK per processor type, plus one for all of them. Only the small native libraries differ.
    splits.abi {
        isEnable = providers.gradleProperty("splitAbis").isPresent
        reset()
        include("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
        isUniversalApk = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "DebugProbesKt.bin")
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        textReport = true
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "OldTargetApi", "NewerVersionAvailable")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.foundation.ExperimentalFoundationApi",
            "kotlinx.coroutines.ExperimentalCoroutinesApi",
        )
    }
}

/** Packages the smaller Opus copies in `sounds`, and the web app's own files where there is no copy. */
abstract class CopySounds : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sounds: DirectoryProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val compressed: DirectoryProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @get:Inject
    abstract val files: FileSystemOperations

    @TaskAction
    fun copy() {
        val copies = compressed.get().asFile
        files.sync {
            from(copies) { into("sounds") }
            from(sounds) {
                // Tones are synthesized, and the media session doesn't need a silent track.
                exclude("binaural/**", "silence.wav")
                exclude { copies.resolve(it.path.substringBeforeLast('.') + ".opus").isFile }
                into("sounds")
            }
            into(output)
        }
    }
}

androidComponents {
    onVariants { variant ->
        val task = tasks.register<CopySounds>("copy${variant.name.replaceFirstChar(Char::uppercase)}Sounds") {
            sounds.set(rootProject.layout.projectDirectory.dir("../public/sounds"))
            compressed.set(rootProject.layout.projectDirectory.dir("sounds"))
        }
        variant.sources.assets?.addGeneratedSourceDirectory(task, CopySounds::output)
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.kotlinx.coroutines)
    implementation(libs.kotlinx.serialization)
    implementation(libs.media3.exoplayer)

    testImplementation(libs.junit)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.compose.ui.test)
    debugImplementation(libs.compose.ui.test.manifest)
}
