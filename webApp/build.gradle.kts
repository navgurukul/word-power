import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

// Word Power on the web (vocab.navgurukul.org): the shared app in the browser, built with Kotlin/Wasm.
// Everything a learner sees is in :shared. `./gradlew :webApp:wasmJsBrowserDistribution` builds the site into
// webApp/build/dist/wasmJs/productionExecutable; .github/workflows/web.yml publishes it on GitHub Pages.
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

val composeVersion = "1.11.1"

// One version for every platform: the Android app's versionName, shown in Settings.
val appVersion: String = Regex("versionName = \"([^\"]+)\"")
    .find(rootProject.file("app/build.gradle.kts").readText())!!.groupValues[1]

// The word lists come with the page: the Android app's copy (one copy in git), plus files.txt naming them, which
// the page reads first.
val webContent by tasks.registering(Sync::class) {
    from(rootProject.file("app/src/main/assets/content"))
    into(layout.buildDirectory.dir("generated/webContent/content"))
    doLast {
        val dir = destinationDir
        dir.resolve("files.txt").writeText(dir.listFiles()!!.map { it.name }.filter { it.endsWith(".csv") }.sorted().joinToString("\n"))
        dir.resolve("version.txt").writeText(appVersion)
    }
}

// The landing page (index.html) is plain HTML; it uses the app's own fonts and tour pictures, copied from :shared
// into landing/ so there is one copy in git.
val landingAssets by tasks.registering(Sync::class) {
    val res = rootProject.file("shared/src/commonMain/composeResources")
    from(res.resolve("font")) { include("baloo2_extrabold.ttf", "synonym_regular.otf", "synonym_semibold.otf") }
    from(res.resolve("drawable")) { include("art_*.webp") }
    into(layout.buildDirectory.dir("generated/landing/landing"))
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName = "wordpower"
        browser { commonWebpackConfig { outputFileName = "wordpower.js" } }
        binaries.executable()
    }
    sourceSets {
        val wasmJsMain by getting {
            resources.srcDir(webContent.map { it.destinationDir.parentFile })
            resources.srcDir(landingAssets.map { it.destinationDir.parentFile })
            dependencies {
                implementation(project(":shared"))
                implementation("org.jetbrains.compose.runtime:runtime:$composeVersion")
                implementation("org.jetbrains.compose.foundation:foundation:$composeVersion")
                implementation("org.jetbrains.compose.ui:ui:$composeVersion")
                implementation("org.jetbrains.compose.components:components-resources:$composeVersion")
            }
        }
    }
}

compose.resources {
    publicResClass = false
    packageOfResClass = "org.navgurukul.wordpower.web.resources"
    generateResClass = always
}

// app.html starts every download at once, so it needs the names and sizes of the files (they change with every build).
tasks.matching { it.name == "wasmJsBrowserDistribution" }.configureEach {
    val site = layout.buildDirectory.dir("dist/wasmJs/productionExecutable")
    doLast {
        val out = site.get().asFile
        val parts = out.walkTopDown().filter { f ->
            val p = f.relativeTo(out).invariantSeparatorsPath
            p.endsWith(".wasm") || p == "wordpower.js" || (p.startsWith("content/") && (f.extension == "csv" || f.name == "files.txt" || f.name == "version.txt")) ||
                (p.startsWith("composeResources/") && ("/font/" in p || f.name.startsWith("Noto")))
        }.sortedBy { it.relativeTo(out).invariantSeparatorsPath }.map { f ->
            val zipped = ByteArrayOutputStream().also { b -> GZIPOutputStream(b).use { z -> f.inputStream().use { it.copyTo(z) } } }.size()
            "['${f.relativeTo(out).invariantSeparatorsPath}', ${zipped / 1024 + 1}]"
        }.toList()
        val page = out.resolve("app.html")
        val text = page.readText()
        check("/*PARTS*/" in text && parts.count { ".wasm" in it } == 2) { "app.html has no place for the file list, or the app's parts changed: $parts" }
        page.writeText(text.replace("/*PARTS*/", parts.joinToString(", ")))
    }
}
