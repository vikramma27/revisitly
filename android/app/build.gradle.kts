plugins { alias(libs.plugins.android.application); alias(libs.plugins.kotlin.compose); alias(libs.plugins.kotlin.serialization) }

android {
    namespace = "com.revisitly.app"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig { applicationId = "com.revisitly.app"; minSdk = 29; targetSdk = 36; versionCode = 20; versionName = "2.0.0" }
    // The world is drawn from the very files the browser uses.
    sourceSets["main"].assets.directories += "../../web/world"
    androidResources { localeFilters += "en"; ignoreAssetsPatterns += "!*.js" }
    signingConfigs {
        val key = System.getenv("REVISITLY_KEYSTORE")
        if (!key.isNullOrEmpty()) create("release") { storeFile = file(key); storePassword = System.getenv("REVISITLY_KEYSTORE_PASSWORD"); keyAlias = System.getenv("REVISITLY_KEY_ALIAS"); keyPassword = System.getenv("REVISITLY_KEY_PASSWORD") }
    }
    buildTypes {
        release { isMinifyEnabled = true; isShrinkResources = false; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "rules.pro"); signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug") }
        // The same small app with the photographer's screen in it (src/bench). It is never given away.
        create("bench") { initWith(getByName("release")); applicationIdSuffix = ".bench"; signingConfig = signingConfigs.getByName("debug"); matchingFallbacks += "release" }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17; isCoreLibraryDesugaringEnabled = true }
    dependenciesInfo { includeInApk = false; includeInBundle = false }
    packaging { resources { excludes += listOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/*.version", "/META-INF/LICENSE*", "/META-INF/NOTICE*", "/META-INF/DEPENDENCIES", "DebugProbesKt.bin", "/kotlin/**", "/kotlin-tooling-metadata.json") } }
    lint { checkReleaseBuilds = false }
    testOptions { unitTests.all { it.systemProperty("repo", rootDir.parent); it.testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL } } }
}
kotlin { compilerOptions { jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17 } }

dependencies {
    coreLibraryDesugaring(libs.desugar)
    implementation(platform(libs.compose.bom)); implementation(libs.compose.ui); implementation(libs.compose.foundation); implementation(libs.compose.animation)
    implementation(libs.activity); implementation(libs.core); implementation(libs.splash)
    implementation(libs.serialization); implementation(libs.coroutines); implementation(libs.jsoup)
    implementation(libs.genai.prompt); implementation(libs.ocr); implementation(libs.play.auth)
    testImplementation(libs.junit)
}
