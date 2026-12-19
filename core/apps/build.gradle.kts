plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.codrutsoft.codysettings.core.apps"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        consumerProguardFiles("consumer-rules.pro")
        minSdk = 28
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    api(libs.kotlinx.coroutines.android)
    implementation(project(":core:logging"))
    api(project(":core:shizuku"))
}
