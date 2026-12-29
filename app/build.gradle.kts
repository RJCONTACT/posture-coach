plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.posturecoach"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.posturecoach"
        minSdk = 28
        targetSdk = 35
        versionCode = 10
        versionName = "0.10"
        ndk { abiFilters += "arm64-v8a" }
    }
    // Signed with this computer's debug key: fine for installing directly, not for the Play Store.
    buildTypes { release { signingConfig = signingConfigs.getByName("debug") } }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.maxHeapSize = "2g" } } }
    androidResources { noCompress += "task" }
}
// The Markdown files in /exercises and /plans are the app's only exercise data.
abstract class CopyMarkdown : DefaultTask() {
    @get:InputDirectory abstract val exercises: DirectoryProperty
    @get:InputDirectory abstract val plans: DirectoryProperty
    @get:OutputDirectory abstract val out: DirectoryProperty
    @get:Inject abstract val fs: FileSystemOperations
    @TaskAction fun run() { fs.sync { into(out); from(exercises) { into("exercises") }; from(plans) { into("plans") } } }
}
val copyMarkdown = tasks.register<CopyMarkdown>("copyMarkdown") {
    exercises.set(rootProject.file("exercises")); plans.set(rootProject.file("plans"))
}
androidComponents.onVariants { it.sources.assets?.addGeneratedSourceDirectory(copyMarkdown, CopyMarkdown::out) }

dependencies {
    implementation(project(":core"))
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("com.google.mediapipe:tasks-vision:0.10.26.1")
    testImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
}
