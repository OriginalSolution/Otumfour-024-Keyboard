plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "gh.otumfour.o24"
    compileSdk = 36

    defaultConfig {
        applicationId = "gh.otumfour.o24"
        minSdk = 24
        targetSdk = 36
        versionCode = 34
        versionName = "1.0.33"
        // Otumfour backend on Hostinger (api.otumfour.com). The OpenAI and Tenor keys stay on that server.
        buildConfigField("String", "O24_AI_URL", "\"https://api.otumfour.com/o24-ai\"")
        buildConfigField("String", "O24_GIF_URL", "\"https://api.otumfour.com/o24-gif\"")
        buildConfigField("String", "OTUMFOUR_API_BASE", "\"https://api.otumfour.com\"")
        // Public client key for api.otumfour.com. Not a secret: it ships in every APK and only
        // identifies the app. Limits run per hashed install id on the server.
        buildConfigField("String", "O24_AI_ANON", "\"otm_pub_ovD4rj8Rt5U3rEKmi479uhQM3TRCXWAP\"")
        // Akan API (Twi normalize and translate) on the same server. Overridable in Settings, AI page.
        buildConfigField("String", "AKAN_API_URL", "\"https://api.otumfour.com/akan-api\"")
        buildConfigField("String", "AKAN_API_KEY", "\"otm_pub_ovD4rj8Rt5U3rEKmi479uhQM3TRCXWAP\"")
        // Otumfour Plus on Google Play: one subscription with monthly and yearly base plans.
        buildConfigField("String", "PLUS_PRODUCT_ID", "\"otumfour_plus\"")
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    signingConfigs {
        create("testRelease") {
            // GitHub Actions sets unset secrets to empty strings. An empty value must
            // not replace the committed test key (alias o24, password o24keyboard).
            fun envOrDefault(name: String, default: String): String =
                System.getenv(name)?.takeIf { it.isNotBlank() } ?: default

            storeFile = file(envOrDefault("KEYSTORE_FILE", "../keystore/o24-test.jks"))
            storePassword = envOrDefault("KEYSTORE_PASSWORD", "o24keyboard")
            keyAlias = envOrDefault("KEY_ALIAS", "o24")
            keyPassword = envOrDefault("KEY_PASSWORD", "o24keyboard")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("testRelease")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.viewpager2:viewpager2:1.1.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.android.billingclient:billing:9.1.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
