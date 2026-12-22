plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.babel.tower"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.babel.tower"
        minSdk = 26
        targetSdk = 35
        versionCode = 7
        versionName = "0.7"
        // phones only: the on-device translator ships a native library per ABI
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    // tables of ciphers no PDF uses, brought in by the PDF reader
    packaging { resources.excludes += setOf("org/bouncycastle/pqc/crypto/picnic/**", "org/bouncycastle/pqc/crypto/sike/**") }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { it.systemProperty("roborazzi.test.record", "true"); it.systemProperty("shots.dir", project.layout.buildDirectory.dir("shots").get().asFile.absolutePath); System.getProperty("web.check")?.let { v -> it.systemProperty("web.check", v) }; it.testLogging.showStandardStreams = System.getProperty("web.check") == "true" }
        }
    }
}

// The course and the dictionaries, compiled from the sources at the repository root into one database (see tools/build_content.py).
val content = layout.buildDirectory.dir("generated/content")
val buildContent by tasks.registering(Exec::class) {
    val repo = rootProject.layout.projectDirectory.dir("..")
    description = "Compiles curriculum_v3/ and the word lists into content.db"
    inputs.files(repo.file("tools/build_content.py"), repo.file("data/words.json"), repo.file("data/en_phrases.txt"), repo.file("es/words.json"), repo.file("es/conj.json"), repo.file("ja/words.json"), repo.file("ja/yomi.txt"))
    inputs.files(fileTree(repo.dir("tools/content")) { include("*.py") }, fileTree(repo.dir("curriculum_v3")) { include("**/*.json") },
        fileTree(repo.dir("ja/d")), fileTree(repo.dir("ja/z")), fileTree(repo.dir("es/dict")), fileTree(repo.dir("dict")))
    outputs.dir(content)
    workingDir(repo)
    commandLine("python3", "tools/build_content.py", "--out", content.get().file("content.db").asFile.absolutePath)
}
android.sourceSets["main"].assets.srcDir(content)
tasks.named("preBuild") { dependsOn(buildContent) }

dependencies {
    implementation(project(":core"))
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("org.jsoup:jsoup:1.18.3")
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")

    // JVM screenshot tests (Robolectric native graphics + Roborazzi), no emulator needed
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.40.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.40.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
