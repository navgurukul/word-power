import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// Word Power for Windows (and Linux): a window around the shared app. Everything a learner sees is in :shared.
plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

// One version for every platform: the Android app's versionName, unless desktopApp/version.txt holds a newer one.
// Windows upgrades an installed copy (RMS pushes included) only to a higher version, so CI (windows.yml) works out
// the version once and passes it as -PdesktopVersion: the higher of those two, or the next patch after the newest
// published desktop release when that is not higher. Local builds without it use the rule here.
fun versionParts(v: String, from: String): List<Int> = v.split('.').map {
    it.toIntOrNull() ?: throw GradleException("$from: \"$v\" is not a version like 1.2.10")
}
fun isHigher(a: List<Int>, b: List<Int>): Boolean =
    (0 until maxOf(a.size, b.size)).map { a.getOrElse(it) { 0 } - b.getOrElse(it) { 0 } }.firstOrNull { it != 0 }?.let { it > 0 } ?: false
val androidVersion: String = Regex("versionName = \"([^\"]+)\"")
    .find(rootProject.file("app/build.gradle.kts").readText())!!.groupValues[1]
val fileVersion: String = project.file("version.txt").takeIf { it.isFile }?.readLines().orEmpty()
    .firstOrNull { it.isNotBlank() && !it.startsWith("#") }.orEmpty().trim()
val appVersion: String = (findProperty("desktopVersion") as String?)?.trim()?.takeIf { it.isNotEmpty() }
    ?.also { versionParts(it, "-PdesktopVersion") }
    ?: fileVersion.takeIf { it.isNotEmpty() && isHigher(versionParts(it, "desktopApp/version.txt"), versionParts(androidVersion, "versionName")) }
    ?: androidVersion
// -PstoreBuild=true is the Microsoft Store build (packed as MSIX by desktopApp/msix/make-msix.ps1). The Store updates
// it, so it never looks for a newer version itself, and its stats say distribution=ms_store.
val storeBuild: Boolean = (findProperty("storeBuild") as String?) == "true"
// Where installed copies look for a newer version (GitHub "owner/repo"; empty = never look).
val releasesRepo: String = if (storeBuild) "" else (findProperty("desktopReleasesRepo") as String?) ?: "navgurukul/word-power-desktop"
// Usage stats: the "Word Power Desktop" web stream's measurement id (in the same Google Analytics property as the
// phones) and its Measurement Protocol API secret, which CI passes from the GA_API_SECRET secret. No secret = events
// wait on disk until a build that has it.
val gaStream: String = (findProperty("gaStream") as String?)?.takeIf { it.isNotBlank() } ?: "G-FR3KRZLCCE"
val gaSecret: String = (findProperty("gaApiSecret") as String?).orEmpty()
// -PmachineInstall=true builds the installer for every user of a computer, into Program Files (what IT tools such as
// RMS push to Sama laptops, silently, as SYSTEM). Without it, the installers are for the current user, no admin.
val machineInstall: Boolean = (findProperty("machineInstall") as String?) == "true"

kotlin { jvmToolchain(17) }

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    testImplementation("junit:junit:4.13.2")
}

// The word lists ship inside the app: the same files as Android's, at /content on the classpath.
sourceSets.main { resources.srcDir(rootProject.file("app/src/main/assets")) }

compose.desktop {
    application {
        mainClass = "org.navgurukul.wordpower.desktop.MainKt"
        jvmArgs += listOf("-Dwordpower.releases=$releasesRepo", "-Xss2m", "-XX:+UseSerialGC", "-Xmx512m")
        jvmArgs += listOf("-Dwordpower.ga.stream=$gaStream", "-Dwordpower.ga.secret=$gaSecret")
        if (machineInstall) jvmArgs += "-Dwordpower.install=machine"
        if (storeBuild) jvmArgs += "-Dwordpower.install=store"
        // Shown the moment the installed app starts, until the window is ready (that takes a while on a slow laptop).
        jvmArgs += listOf("-splash:\$APPDIR/resources/splash.png")

        nativeDistributions {
            // Files in resources/common go to the installed app's resources folder (the splash image).
            appResourcesRootDir.set(project.layout.projectDirectory.dir("resources"))
            targetFormats(TargetFormat.Exe, TargetFormat.Msi, TargetFormat.Deb, TargetFormat.AppImage)
            packageName = "Word Power"
            packageVersion = appVersion
            description = "English words that stay with you"
            vendor = "NavGurukul"
            copyright = "NavGurukul Foundation for Social Welfare"
            // Only the parts of Java the app uses, to keep the download small.
            modules("java.desktop", "jdk.unsupported", "jdk.management")

            windows {
                iconFile.set(project.file("icons/word-power.ico"))
                menuGroup = "Word Power"
                shortcut = true
                menu = true
                // Normally for this user only: no administrator password needed. The all-users build is for IT tools.
                perUserInstall = !machineInstall
                dirChooser = false
                // Never change: it is how Windows knows a new installer upgrades the old one.
                upgradeUuid = "6f1b4d2e-8c3a-4e5f-9b7d-2a1c0e9f4b31"
            }
            linux {
                iconFile.set(project.file("icons/word-power.png"))
                packageName = "word-power"
                menuGroup = "Education"
                shortcut = true
            }
        }

        buildTypes.release.proguard {
            isEnabled.set(true)
            obfuscate.set(false)
            configurationFiles.from(project.file("proguard-rules.pro"))
        }
    }
}
