import com.android.build.gradle.internal.tasks.ManagedDeviceInstrumentationTestTask
import com.android.build.gradle.tasks.PackageAndroidArtifact
import com.android.compose.screenshot.tasks.PreviewScreenshotValidationTask

plugins {
    alias(libs.plugins.android)
    alias(libs.plugins.gitVersion)
    alias(libs.plugins.googlePlayPublish)
    alias(libs.plugins.hilt)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.ksp)
    alias(libs.plugins.kotlin.seriazliation)
    alias(libs.plugins.screenshot)
}

val isCI = System.getenv("CI").toBoolean()

java.toolchain.languageVersion = JavaLanguageVersion.of(17)

android {
    namespace = "io.github.gmazzo.android.livewallpaper.weather"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        minSdk = 26
        targetSdk = compileSdk
        versionCode = gitVersion.provider { (tagsCount() + commitsCount()).toString() }.get().toInt()
        versionName = gitVersion.toString()

        buildConfigField("String", "FORECAST_ENDPOINT", "\"https://api.met.no/weatherapi/\"")
        buildConfigField(
            "String",
            "REVERSE_GEOCODING_ENDPOINT",
            "\"https://api.bigdatacloud.net/data/\""
        )
        buildConfigField(
            "String",
            "REVERSE_GEOCODING_KEY",
            providers.gradleProperty("reverseGeocodingKey").map { "\"$it\"" }.orNull.toString()
        )

        testInstrumentationRunner = "io.github.gmazzo.android.livewallpaper.weather.HiltJUnitRunner"
    }

    providers.gradleProperty("signingPassword").orNull?.takeUnless { it.isBlank() }
        ?.let { signingPassword ->
            buildTypes {
                release {
                    signingConfig = signingConfigs.create("release") {
                        storeFile = file("release.keystore")
                        storePassword = signingPassword
                        keyAlias = "tree-wallpaper"
                        keyPassword = signingPassword
                    }
                }
            }
        }

    buildTypes {
        debug {
            enableUnitTestCoverage = true
            enableAndroidTestCoverage = true
        }
        configureEach {
            optimization.enable = true
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    testOptions {
        animationsDisabled = isCI
        managedDevices.localDevices.register("emulator") {
            device = "Small Phone"
            apiLevel = 36
            systemImageSource = "aosp"
        }
    }

    experimentalProperties["android.experimental.enableScreenshotTest"] = true

    packaging {
        resources {
            excludes += "META-INF/LICENSE*"
            excludes += "META-INF/**/MANIFEST.MF"
        }
    }
}

dependencies {
    ksp(libs.androidx.hilt.compiler)
    ksp(libs.hilt.compiler)
    ksp(libs.kotlin.metadata)
    kspAndroidTest(libs.hilt.compiler)

    implementation(platform(libs.kotlin.bom))
    implementation(platform(libs.androidx.compose))
    implementation(libs.androidx.compose.activity)
    implementation(libs.androidx.compose.constraintLayout)
    implementation(libs.androidx.compose.material)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.compose.uiToolingPreview)
    debugImplementation(libs.androidx.compose.uiTooling)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.hilt.workManager)
    implementation(libs.androidx.startUp)
    implementation(libs.androidx.tracing)
    implementation(libs.androidx.work)
    implementation(libs.composable.icons)
    implementation(libs.hilt)
    implementation(platform(libs.kotlin.coroutines))
    implementation(libs.kotlin.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.retrofit)
    implementation(libs.solarevents)

    testImplementation(libs.hilt.testing)
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.coroutines.test)

    screenshotTestImplementation(libs.androidx.compose.uiTooling)

    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.espresso)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.work.test)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.hilt.testing)
    androidTestImplementation(libs.kotlin.coroutines.test)
    androidTestImplementation(libs.bundles.screenshot.validation) {
        isTransitive = false
    }
}

val updateSnapshotTests = tasks.register<Sync>("updateSnapshotTests") {
    android.testOptions.animationsDisabled = true

    val emulatorTask = tasks.getByName<ManagedDeviceInstrumentationTestTask>("emulatorDebugAndroidTest") {
        ignoreFailures = true
    }

    from(emulatorTask.resultsDir, emulatorTask.getAdditionalTestOutputDir())
    into(layout.projectDirectory.dir("src/androidTest/assets/"))
    include("**/screenshots/*.png")
}

tasks.register("updateSpecs") {
    dependsOn(tasks.updateScreenshotTest, updateSnapshotTests)
}

tasks.withType<Test>().matching { "Screenshot" in it.name }.configureEach {
    failOnNoDiscoveredTests = false
}

tasks.check {
    dependsOn(
        tasks.withType<PackageAndroidArtifact>(),
        tasks.validateScreenshotTest,
    )
}

tasks.withType<PreviewScreenshotValidationTask>().configureEach {
    testEngineInput.threshold = .01f
}