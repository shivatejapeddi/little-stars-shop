plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.gms.google-services")
}

android {
    namespace = "com.littlestars.shop"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.littlestars.shop"
        minSdk = 23
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        val razorpayKey = providers.gradleProperty("RAZORPAY_KEY_ID").orElse("").get()
        val paymentOrderUrl = providers.gradleProperty("PAYMENT_ORDER_URL").orElse("").get()
        buildConfigField("String", "RAZORPAY_KEY_ID", "\"$razorpayKey\"")
        buildConfigField("String", "PAYMENT_ORDER_URL", "\"$paymentOrderUrl\"")
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform("com.google.firebase:firebase-bom:34.13.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.razorpay:checkout:1.6.40")
}
