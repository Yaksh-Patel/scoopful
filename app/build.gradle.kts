import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("androidx.baselineprofile")
}

android {
    namespace = "com.yaksh.thali"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.yaksh.thali"
        // ML Kit GenAI Prompt API requires 26+. Target device is Pixel 9, so this is academic,
        // but the dependency will refuse to build below it.
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "1.3"
        ndk {
            // Every phone sold in India in years: 64-bit ARM, plus 32-bit ARM for older/cheaper ones (2026-10-29).
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    buildFeatures {
        compose = true
    }

    // The release key lives outside every repo (~/.thali/, or THALI_KEYSTORE_PROPERTIES). Never
    // put a keystore or its passwords in this folder. Without it, release builds come out unsigned.
    val keystoreProps = file(System.getenv("THALI_KEYSTORE_PROPERTIES") ?: "${System.getProperty("user.home")}/.thali/keystore.properties")
    if (keystoreProps.exists()) {
        val p = Properties().apply { keystoreProps.inputStream().use(::load) }
        signingConfigs.create("release") {
            storeFile = file(p.getProperty("storeFile"))
            storePassword = p.getProperty("storePassword")
            keyAlias = p.getProperty("keyAlias")
            keyPassword = p.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// The golden set ships inside DEBUG builds only, for the on-device eval runner
// (src/debug/.../eval). Copied at build time so it can never drift from evals/golden.jsonl.
val evalAssetsDir = layout.buildDirectory.dir("generated/evalAssets")
val copyGoldenSet by tasks.registering(Copy::class) {
    from(rootProject.file("evals/golden.jsonl"))
    into(evalAssetsDir)
}
android.sourceSets.getByName("debug").assets.srcDir(evalAssetsDir)
tasks.named("preBuild") { dependsOn(copyGoldenSet) }

// JVM tests read these directly (golden set, food-matching key, the food DB). Declared as inputs so
// editing one re-runs the tests instead of Gradle reporting a stale UP-TO-DATE pass.
tasks.withType<Test>().configureEach {
    inputs.file(rootProject.file("evals/golden.jsonl"))
    inputs.file(rootProject.file("evals/match_key.tsv"))
    inputs.file(file("src/main/assets/thali-foods.db"))
    // `./eval cloud` passes these to CloudEvalRun (skipped without them); never cached.
    val cloud = listOf("cloudEval", "cloudSubset", "cloudModel", "cloudVariant", "cloudPaceMs", "cloudProvider", "cloudBatch", "photoEval")
    cloud.forEach { p -> project.findProperty(p)?.let { systemProperty("thali.$p", it) } }
    if (project.hasProperty("cloudEval") || project.hasProperty("photoEval")) outputs.upToDateWhen { false }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

composeCompiler {
    // Classes from outside the module that are immutable, so composables taking them can skip.
    stabilityConfigurationFiles.add(rootProject.layout.projectDirectory.file("app/compose-stability.conf"))
    // `./gradlew :app:assembleRelease -PcomposeReports` writes which composables skip, and why not,
    // to app/build/compose_compiler/. Off by default: it slows every compile.
    if (project.hasProperty("composeReports")) {
        reportsDestination = layout.buildDirectory.dir("compose_compiler")
        metricsDestination = layout.buildDirectory.dir("compose_compiler")
    }
}

// The baseline profile (Play's ahead-of-time compile list for startup and the first screens) comes
// from :baselineprofile. It is generated only on request, never during a normal build:
//   ./gradlew :app:generateReleaseBaselineProfile
// and lands in src/release/generated/baselineProfiles/, which is committed and shipped in release.
baselineProfile {
    saveInSrc = true
    automaticGenerationDuringBuild = false
}

androidComponents {
    // The plugin makes nonMinifiedRelease (to collect the profile) and benchmarkRelease (to measure
    // it) by copying release, including its signing key from ~/.thali. They are only ever installed
    // over the debug build on the AVD, so sign them with the debug key instead. Runs after the
    // plugin's own finalizeDsl (registered when it was applied, above), so it sees those build types.
    // `release` itself is untouched.
    finalizeDsl { android ->
        listOf("nonMinifiedRelease", "benchmarkRelease").forEach { name ->
            android.buildTypes.findByName(name)?.signingConfig = android.signingConfigs.getByName("debug")
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    // The full rounded icon set for the redesigned screens (Yaksh, 2026-10-23: size isn't a constraint
    // for a better UI). R8 strips the unused icons from release builds.
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")

    // On-device Gemini Nano. Beta; structured output is alpha.
    implementation("com.google.mlkit:genai-prompt:1.0.0-beta4")
    implementation("com.google.mlkit:genai-schema:1.0.0-alpha1")
    // Barcodes: Google's code scanner, unbundled in Play services. It shows its own camera screen, so
    // the app needs no camera permission and carries no scanning model.
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.health.connect:connect-client:1.1.0")
    // Installs the baseline profile on sideloaded APKs too (Play does it itself). Compose already pulls
    // it in; declared so it stays whatever Compose does. 1.4.x needs compileSdk 34+.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    baselineProfile(project(":baselineprofile"))
    testImplementation("junit:junit:4.13.2")
    // Real org.json for JVM tests (android.jar's copy is a stub); BasisRulesTest reads golden.jsonl.
    testImplementation("org.json:json:20240303")
    // Real SQLite for JVM tests: FoodMatcherGoldenTest reads the bundled food database asset.
    testImplementation("org.xerial:sqlite-jdbc:3.46.1.3")
    ksp("com.google.mlkit:genai-schema-compiler:1.0.0-alpha1")
}
