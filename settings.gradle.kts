pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    // PREFER_SETTINGS: the Kotlin/Wasm plugin (webApp) adds its own repositories for Node.js, Yarn and Binaryen; the
    // ones below are used instead.
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        google(); mavenCentral()
        // The tools that build the web app.
        ivy("https://nodejs.org/dist") {
            patternLayout { artifact("v[revision]/[artifact](-v[revision]-[classifier]).[ext]") }
            metadataSources { artifact() }
            content { includeModule("org.nodejs", "node") }
        }
        ivy("https://github.com/yarnpkg/yarn/releases/download") {
            patternLayout { artifact("v[revision]/[artifact](-v[revision]).[ext]") }
            metadataSources { artifact() }
            content { includeModule("com.yarnpkg", "yarn") }
        }
        ivy("https://github.com/WebAssembly/binaryen/releases/download") {
            patternLayout { artifact("version_[revision]/[module]-version_[revision]-[classifier].[ext]") }
            metadataSources { artifact() }
            content { includeModule("com.github.webassembly", "binaryen") }
        }
    }
}
rootProject.name = "WordPower"
// shared: the learning logic and every screen, in Kotlin Multiplatform, for Android, iPhone, computers and the web.
// app: the Android app around it. The iPhone app is iosApp/ (an Xcode project).
// desktopApp: the Windows (and later Linux) app around it.
include(":shared")
include(":app")
// voice: NavGurukul's own voice and its engine, downloaded by Play when no other app of ours on the phone has them.
include(":voice")
include(":desktopApp")
// webApp: the web app around it (vocab.navgurukul.org).
include(":webApp")

// Fonts. The app's text font, Synonym, may not be passed on, so it is not in this repository: tools/get_fonts.sh gets
// it from Fontshare into fonts/brand (git ignores it). Without it the build uses Hind (fonts/open, SIL OFL).
// The copies below are made before every build. A release passes -PrequireBrandFonts=true, and stops without Synonym.
run {
    val fonts = mapOf("regular" to "Regular", "medium" to "Medium", "semibold" to "SemiBold", "bold" to "Bold")
    val brand = fonts.keys.associateWith { file("fonts/brand/synonym_$it.otf") }
    val haveBrand = brand.values.all { it.isFile }
    if (!haveBrand && providers.gradleProperty("requireBrandFonts").orNull == "true")
        throw GradleException("Synonym is missing: run bash tools/get_fonts.sh, then build again.")
    val places = mapOf("shared/src/commonMain/composeResources/font" to fonts.keys, "app/src/main/res/font" to setOf("semibold", "bold"))
    for ((folder, weights) in places) for (w in weights) {
        val from = if (haveBrand) brand.getValue(w) else file("fonts/open/Hind-${fonts[w]}.ttf")
        val to = file("$folder/synonym_$w.otf")
        if (!to.isFile || !to.readBytes().contentEquals(from.readBytes())) from.copyTo(to, overwrite = true)
    }
}
