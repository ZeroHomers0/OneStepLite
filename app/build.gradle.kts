import java.security.MessageDigest
import groovy.json.JsonSlurper

plugins {
    alias(libs.plugins.android.application)
}

// version.json stays the single source of truth: build.ps1 reads it, and the
// runtime marker asserted by both build paths lives there too.
val versionFile = rootProject.layout.projectDirectory.file("version.json")
val versionInfo = JsonSlurper().parseText(providers.fileContents(versionFile).asText.get()) as Map<*, *>
val appVersionName = versionInfo["name"] as String
val appVersionCode = (versionInfo["code"] as Number).toInt()
val identitySources = layout.buildDirectory.dir("generated/buildIdentity")
val modernXposed = providers.gradleProperty("modernXposed").map(String::toBoolean).orElse(false).get()
if (modernXposed) layout.buildDirectory.set(layout.projectDirectory.dir("build/modern"))
val modernSources = layout.buildDirectory.dir("generated/modernSources")
val generateModernSources by tasks.registering(Exec::class) {
    val source = layout.projectDirectory.dir("src/main")
    val script = rootProject.file("tools/generate_modern_sources.py")
    inputs.dir(source)
    inputs.file(script)
    outputs.dir(modernSources)
    val python = if (System.getProperty("os.name").lowercase().contains("windows")) "python" else "python3"
    commandLine(python, script.absolutePath, source.asFile.absolutePath, modernSources.get().asFile.absolutePath)
}
val generateBuildIdentity by tasks.registering(Exec::class) {
    inputs.file(versionFile)
    inputs.file(rootProject.file("tools/generate_build_identity.py"))
    outputs.dir(identitySources)
    val python = if (System.getProperty("os.name").lowercase().contains("windows")) "python" else "python3"
    commandLine(python, rootProject.file("tools/generate_build_identity.py").absolutePath,
        "--version", versionFile.asFile.absolutePath, "--output", identitySources.get().asFile.absolutePath)
}

android {
    sourceSets.getByName("main").apply {
        if (modernXposed) {
            java.setSrcDirs(listOf(modernSources.get().dir("java").asFile, "src/modern/java"))
            assets.setSrcDirs(listOf(modernSources.get().dir("assets").asFile))
            manifest.srcFile(modernSources.get().file("AndroidManifest.xml").asFile)
            resources.srcDir("src/modern/resources")
            res.srcDir("src/modern/res")
        }
        java.srcDir(identitySources.get().asFile)
    }
    namespace = "io.github.zerohomers0.onesteplite"
    compileSdk = 37

    // Pinned so a clean machine and CI resolve the same toolchain the release
    // notes name; the NDK version also drives the packaged ARM64 library.
    buildToolsVersion = "36.0.0"
    ndkVersion = "28.2.13676358"

    defaultConfig {
        applicationId = "io.github.zerohomers0.onesteplite"
        minSdk = 34
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName

        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    // Lint runs in CI. The baseline records the findings that are inherent to
    // an LSPosed module; anything new still fails the build.
    lint {
        baseline = file("lint-baseline.xml")
        abortOnError = true
        checkReleaseBuilds = true
    }

    // The release key never lives in the repository. Provide it through the
    // environment; without it the release build stays unsigned.
    signingConfigs {
        create("release") {
            val storePath = System.getenv("ONESTEPLITE_KEYSTORE")
            if (storePath != null) {
                storeFile = file(storePath)
                storePassword = System.getenv("ONESTEPLITE_STORE_PASSWORD")
                keyAlias = System.getenv("ONESTEPLITE_KEY_ALIAS")
                keyPassword = System.getenv("ONESTEPLITE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (System.getenv("ONESTEPLITE_KEYSTORE") != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    externalNativeBuild {
        ndkBuild {
            path = file("src/main/cpp/Android.mk")
        }
    }

    sourceSets.getByName("test").java.srcDir(rootProject.file("tests/junit"))
    if (modernXposed) sourceSets.getByName("test").java.srcDir(rootProject.file("tests/modern"))
    testOptions.unitTests.isReturnDefaultValues = true

    packaging {
        // Compress DEX for distribution while keeping the native library mmap-ready.
        dex {
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

tasks.named("preBuild") {
    dependsOn(generateBuildIdentity)
    if (modernXposed) dependsOn(generateModernSources)
}

dependencies {
    // Provided by the Xposed framework at runtime; never packaged into the APK.
    if (modernXposed) {
        compileOnly("io.github.libxposed:api:102.0.0")
        testImplementation("io.github.libxposed:api:102.0.0")
    } else {
        compileOnly(files("../libs/xposed-api-82.jar"))
    }
    testImplementation("junit:junit:4.13.2")
}

// Checks the packaged APK the way the module loader will read it: entry class,
// Xposed assets, licence bundle and the uncompressed ARM64 native library.
// The verifier is plain Python so the same check runs on Windows and on CI.
val verifyApk by tasks.registering(Exec::class) {
    dependsOn("assembleRelease")
    val python = if (System.getProperty("os.name").lowercase().contains("windows")) "python" else "python3"
    val output = layout.buildDirectory.dir("outputs/apk/release")
    commandLine(
        python,
        rootProject.file("tools/assert_module_apk.py").absolutePath,
        output.get().asFile.absolutePath,
        "--require-native",
        "--require-compressed-dex",
    )
    if (modernXposed) args("--modern-xposed")
}

// Copies the verified APK to dist/ with the checksum manifest used by releases.
val stageRelease by tasks.registering {
    dependsOn(verifyApk)
    val output = layout.buildDirectory.dir("outputs/apk/release")
    val dist = rootProject.layout.projectDirectory.dir("dist")
    val versionName = android.defaultConfig.versionName
    val signed = System.getenv("ONESTEPLITE_KEYSTORE") != null
    val variantSuffix = if (modernXposed) "-api102" else ""
    doLast {
        val source = output.get().asFile.resolve(if (signed) "app-release.apk" else "app-release-unsigned.apk")
        val name = "OneStepLite-$versionName$variantSuffix" + if (signed) ".apk" else "-unsigned.apk"
        val target = dist.file(name).asFile
        target.parentFile.mkdirs()
        source.copyTo(target, overwrite = true)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(target.readBytes())
            .joinToString("") { byte -> "%02x".format(byte) }
        val checksums = if (variantSuffix.isEmpty()) "SHA256SUMS.txt" else "SHA256SUMS-api102.txt"
        dist.file(checksums).asFile.writeText("$digest  ${target.name}\n")
        logger.lifecycle("Staged ${target.name} ($digest)")
    }
}
