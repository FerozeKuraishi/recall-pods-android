import java.net.URI

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.recall.pods"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.recall.pods"
        minSdk = 31
        targetSdk = 36
        versionCode = 6
        versionName = "0.1.4"
        manifestPlaceholders["appLabel"] = "Recall Pods"
        // HTTPS address that receives "Report this answer" submissions as JSON, or support email fallback.
        val reportUrl = providers.gradleProperty("RECALL_REPORT_URL").getOrElse("")
        val reportEmail = providers.gradleProperty("RECALL_SUPPORT_EMAIL").getOrElse("recallpodssupport@gmail.com")
        buildConfigField("String", "AI_REPORT_URL", "\"$reportUrl\"")
        buildConfigField("String", "AI_REPORT_EMAIL", "\"$reportEmail\"")
    }
    // The published privacy policy is also bundled, so the in-app copy always matches it.
    sourceSets["main"].assets.directories.add(rootProject.file("docs/legal").path)
    // The upload key lives outside the repo. Set RECALL_STORE_FILE and RECALL_STORE_PASSWORD in
    // ~/.gradle/gradle.properties. Without them release builds still work but stay unsigned.
    signingConfigs {
        providers.gradleProperty("RECALL_STORE_FILE").orNull?.let { path ->
            create("release") {
                storeFile = file(path)
                storePassword = providers.gradleProperty("RECALL_STORE_PASSWORD").get()
                keyAlias = "upload"
                keyPassword = storePassword
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            manifestPlaceholders["appLabel"] = "Recall Pods (Debug)"
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// A release without a report receiver would leave "Report this answer" without in-app delivery.
// Debug builds skip this. RECALL_ALLOW_MISSING_REPORT_URL=true allows a release build for local
// testing only; such a build must not be uploaded.
val reportUrlProperty = providers.gradleProperty("RECALL_REPORT_URL").orElse("")
val allowMissingReportUrl = providers.gradleProperty("RECALL_ALLOW_MISSING_REPORT_URL").map { it == "true" }.orElse(false)
val checkReportEndpoint = tasks.register("checkReportEndpoint") {
    val url = reportUrlProperty
    val allowMissing = allowMissingReportUrl
    doLast {
        val value = url.get().trim()
        val parsed: URI? = runCatching { URI(value) }.getOrNull()
        val valid = parsed != null && parsed.scheme.equals("https", ignoreCase = true) && !parsed.host.isNullOrBlank() &&
            parsed.rawUserInfo == null && parsed.rawFragment == null
        if (!valid && !allowMissing.get()) throw GradleException(
            "Release builds need RECALL_REPORT_URL: an https address with a host and no credentials in it, " +
                "for the service that receives AI reports. Set it in ~/.gradle/gradle.properties (outside this repository). " +
                "For a local test build that will not be uploaded, pass -PRECALL_ALLOW_MISSING_REPORT_URL=true.",
        )
    }
}
tasks.configureEach { if (name == "preReleaseBuild") dependsOn(checkReportEndpoint) }

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("androidx.navigation:navigation-compose:2.10.2")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-session:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")
    implementation("androidx.mediarouter:mediarouter:1.7.0")
    implementation("io.coil-kt.coil3:coil-compose:3.6.3")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.6.3")
    implementation("com.squareup.okhttp3:okhttp:5.5.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.17.1")
    implementation("com.google.mlkit:genai-prompt:1.0.0-beta4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
