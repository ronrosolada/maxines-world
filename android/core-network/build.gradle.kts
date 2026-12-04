plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.maxinesworld.corenetwork"
    compileSdk = 35
    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Content host lives in build config, never in source: the public tree keeps a
        // DNS name (maxines.home) instead of a LAN address. Override per machine in
        // ~/.gradle/gradle.properties as maxines.contentBaseUrl / maxines.contentFallbackBaseUrl.
        val contentBaseUrl = providers.gradleProperty("maxines.contentBaseUrl")
            .getOrElse("http://maxines.home")
        val contentFallbackBaseUrl = providers.gradleProperty("maxines.contentFallbackBaseUrl")
            .getOrElse("")
        buildConfigField("String", "CONTENT_BASE_URL", "\"$contentBaseUrl\"")
        buildConfigField("String", "CONTENT_FALLBACK_BASE_URL", "\"$contentFallbackBaseUrl\"")
        val catalogPublicKey = providers.gradleProperty("maxines.catalogPublicKey")
            .getOrElse("GRInTAQ0rt7iKWMnYSk1yW3mv/qbfYBRFFdaOyRlBnY=")
        buildConfigField("String", "CATALOG_PUBLIC_KEY", "\"$catalogPublicKey\"")
    }
    buildFeatures { buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(project(":core-model"))
    implementation(libs.core.ktx)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.coroutines.core)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.tink.android)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.coroutines.test)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.ext.junit)
    androidTestImplementation(libs.okhttp.mockwebserver)
}
