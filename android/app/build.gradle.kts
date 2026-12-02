import java.net.URI
import java.security.MessageDigest
import java.util.Properties
import java.io.FileInputStream
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    // The Flutter Gradle Plugin must be applied after the Android and Kotlin Gradle plugins.
    id("dev.flutter.flutter-gradle-plugin")
}

// Mind: sherpa-onnx Kotlin API. The official AAR is downloaded, checked by SHA-256 and cut down to the JNI part
// (ONNX Runtime comes from the Flutter package sherpa_onnx). Keep the version equal to pubspec.yaml
// (test/mind/sherpa_version_test.dart checks it).
val sherpaOnnxVersion = "1.13.8"

abstract class MindDownloadVerified : DefaultTask() {
    @get:Input
    abstract val url: Property<String>

    @get:Input
    abstract val sha256: Property<String>

    @get:OutputFile
    abstract val outputFile: RegularFileProperty

    @TaskAction
    fun download() {
        val target = outputFile.get().asFile
        if (target.isFile && hash(target) == sha256.get()) return
        target.delete()
        target.parentFile.mkdirs()
        val part = File(target.parentFile, target.name + ".part")
        val connection = URI(url.get()).toURL().openConnection()
        connection.connectTimeout = 30_000
        connection.readTimeout = 60_000
        connection.getInputStream().use { input ->
            part.outputStream().use { output -> input.copyTo(output) }
        }
        val actual = hash(part)
        if (actual != sha256.get()) {
            part.delete()
            throw GradleException("SHA-256 mismatch for ${url.get()}: expected ${sha256.get()}, got $actual")
        }
        if (!part.renameTo(target)) throw GradleException("Cannot save ${target.path}")
    }

    private fun hash(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

val downloadSherpaOnnx = tasks.register<MindDownloadVerified>("downloadSherpaOnnx") {
    url.set("https://github.com/k2-fsa/sherpa-onnx/releases/download/v$sherpaOnnxVersion/sherpa-onnx-$sherpaOnnxVersion.aar")
    sha256.set("633c24321e06b1fe79feafa03ea16cbc0f8a286641e2da3559bac91bdb13bd96")
    outputFile.set(layout.buildDirectory.file("sherpa-onnx/download/sherpa-onnx-$sherpaOnnxVersion.aar"))
}

val slimSherpaOnnx = tasks.register<Zip>("slimSherpaOnnxAar") {
    dependsOn(downloadSherpaOnnx)
    from(zipTree(downloadSherpaOnnx.flatMap { it.outputFile }))
    exclude(
        "jni/armeabi-v7a/**", "jni/x86/**", "jni/x86_64/**",
        "**/libonnxruntime.so", "**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so",
    )
    archiveFileName.set("sherpa-onnx-$sherpaOnnxVersion-jni.aar")
    destinationDirectory.set(layout.buildDirectory.dir("sherpa-onnx/slim"))
}

val keystoreProperties = Properties()
val keystorePropertiesFile = rootProject.file("key.properties")
if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(FileInputStream(keystorePropertiesFile))
}

android {
    namespace = "pro.momin.localmind"
    compileSdk = flutter.compileSdkVersion
    ndkVersion = flutter.ndkVersion

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        // Own id, so this fork installs next to the original. The namespace stays
        // upstream's, to keep merges simple.
        applicationId = "dev.ustno.mind"
        // You can update the following values to match your application needs.
        // For more information, see: https://flutter.dev/to/review-gradle-config.
        minSdk = 26
        targetSdk = flutter.targetSdkVersion
      versionCode = flutter.versionCode
      versionName = flutter.versionName
      multiDexEnabled = true
      // Mind: arm64 only. The app ships no 32-bit or x86 speech libraries, so other ABIs only add size.
      ndk {
          abiFilters += "arm64-v8a"
      }
    }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                keyAlias = keystoreProperties["keyAlias"] as String
                keyPassword = keystoreProperties["keyPassword"] as String
                storeFile = keystoreProperties["storeFile"]?.let { file(it) }
                storePassword = keystoreProperties["storePassword"] as String
            }
        }
    }

    buildTypes {
        release {
            // Use the release signing config when key.properties is provided,
            // otherwise fall back to the debug signing config so contributors
            // without a keystore can still build the project.
            signingConfig = if (keystorePropertiesFile.exists())
                signingConfigs.getByName("release")
            else
                signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

flutter {
    source = "../.."
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")
    // Mind: Kotlin API of sherpa-onnx, see slimSherpaOnnxAar above.
    implementation(files(slimSherpaOnnx.flatMap { it.archiveFile }))
}
