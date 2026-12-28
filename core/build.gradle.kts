import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// The posture algorithm on its own: plain Kotlin, no Android, no camera, no dependencies.
plugins { id("org.jetbrains.kotlin.jvm") }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }
tasks.processResources { from(rootProject.file("exercises")) { into("exercises") } }
tasks.test { inputs.dir(rootProject.file("exercises")); inputs.dir(rootProject.file("plans")) }
dependencies { testImplementation("junit:junit:4.13.2") }
tasks.jar { from(rootProject.file("LICENSE")) { into("META-INF") } }
