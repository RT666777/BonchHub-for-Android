import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use(::load)
}

fun setting(name: String, default: String = ""): String =
    localProperties.getProperty(name) ?: providers.gradleProperty(name).orNull ?: default

val useMockData = setting("bonch.useMockData", "true").toBoolean()
val serverUrl = setting("bonch.baseUrl", "https://demo.invalid/")

require(serverUrl.endsWith("/")) { "bonch.baseUrl must end with a slash" }
require(useMockData || !serverUrl.contains(".invalid")) {
    "Set bonch.baseUrl in local.properties, see Documentation/Configuration.md"
}

android {
    namespace = "org.bonchhub.community"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = setting("bonch.applicationId", "org.bonchhub.community")
        minSdk = 29
        targetSdk = 37
        versionCode = 42
        versionName = "1.0.41"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        if (useMockData) {
            applicationIdSuffix = ".demo"
            versionNameSuffix = "-demo"
        }

        val linkScheme = "bonchhub-demo"
        val calendarAccountType = "$applicationId${applicationIdSuffix.orEmpty()}.calendar"
        manifestPlaceholders["linkScheme"] = linkScheme
        resValue("string", "calendar_account_type", calendarAccountType)

        buildConfigField("boolean", "USE_MOCK_DATA", useMockData.toString())
        buildConfigField("boolean", "DATING_ENABLED", setting("bonch.dating", "true"))
        buildConfigField("String", "BASE_URL", "\"$serverUrl\"")
        buildConfigField("String", "API_KEY", "\"${setting("bonch.apiKey")}\"")
        buildConfigField("String", "LINK_SCHEME", "\"$linkScheme\"")
        buildConfigField("String", "CALENDAR_ACCOUNT_TYPE", "\"$calendarAccountType\"")
        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"${setting("bonch.firebase.projectId")}\"")
        buildConfigField("String", "FIREBASE_APP_ID", "\"${setting("bonch.firebase.appId")}\"")
        buildConfigField("String", "FIREBASE_API_KEY", "\"${setting("bonch.firebase.apiKey")}\"")
        buildConfigField("String", "FIREBASE_SENDER_ID", "\"${setting("bonch.firebase.senderId")}\"")
    }

    val keystorePath = setting("bonch.keystore.path")
    if (keystorePath.isNotEmpty()) {
        signingConfigs.create("release") {
            storeFile = rootProject.file(keystorePath)
            storePassword = setting("bonch.keystore.password")
            keyAlias = setting("bonch.key.alias")
            keyPassword = setting("bonch.key.password")
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    if (useMockData) {
        sourceSets.getByName("main").assets.srcDir("src/mock/assets")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    bundle {
        language {
            enableSplit = false
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.window.size)
    implementation(libs.androidx.compose.material3.nav.suite)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.adaptive)
    implementation(libs.androidx.adaptive.layout)
    implementation(libs.androidx.adaptive.navigation)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)

    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.profileinstaller)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.zxing.core)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.datasource.okhttp)
    implementation(libs.androidx.media3.database)
    implementation(libs.androidx.media3.transformer)
    implementation(libs.androidx.media3.effect)

    implementation(libs.okhttp)
    implementation(libs.retrofit)
    implementation(libs.retrofit.serialization)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.lottie.compose)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
