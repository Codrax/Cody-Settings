plugins {
    alias(libs.plugins.android.library)

}

android {
    namespace = "com.codrutsoft.codysettings.core.preferences"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 28
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

}

dependencies {
    implementation(project(":core:logging"))
    api(libs.kotlinx.coroutines.android)

}
