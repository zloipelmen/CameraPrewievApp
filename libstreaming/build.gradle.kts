// 📦 build.gradle (для libstreaming, переписанный как модуль Gradle)

plugins {
    id("com.android.library")
}

android {
    namespace = "net.majorkernelpanic.streaming"
    compileSdk = 33

    defaultConfig {
        minSdk = 19
        targetSdk = 33
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}

dependencies {
    implementation("androidx.annotation:annotation:1.7.1")
}
