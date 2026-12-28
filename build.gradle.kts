plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.jvm") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
    id("org.jetbrains.kotlin.multiplatform") version "2.0.21" apply false
}
// Optional: -PoutDir=C:/short/path keeps build files out of folders with very long paths.
findProperty("outDir")?.let { out -> allprojects { layout.buildDirectory.set(file("$out/${project.name}")) } }
