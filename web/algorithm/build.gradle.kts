// Turns the algorithm in /core into JavaScript for the web app. There is no second copy of it.
plugins { id("org.jetbrains.kotlin.multiplatform") }
kotlin {
    js(IR) { moduleName = "algorithm"; useEsModules(); browser(); binaries.library() }
    sourceSets.getByName("jsMain") { kotlin.srcDirs(rootProject.file("core/src/main/kotlin"), "src") }
}
