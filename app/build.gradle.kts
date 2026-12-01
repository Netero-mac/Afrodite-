plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.netero.afrodite"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.netero.afrodite"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "1.3.0"
    }

    // Duas versões do mesmo app (mesmo applicationId, uma instala por cima da outra):
    // - padrao:   sem serviço de acessibilidade. Instala normalmente pelo navegador.
    //             O toque duplo bloqueia via "administrador do dispositivo".
    // - completo: com serviço de acessibilidade (bloqueio que mantém a digital) e leitor
    //             de notificações (bolinhas nos apps).
    //             O Google Play Protect bloqueia APKs assim quando baixados pelo navegador,
    //             então esta versão deve ser instalada pelo computador (adb install).
    flavorDimensions += "versao"
    productFlavors {
        create("padrao") {
            dimension = "versao"
            isDefault = true
            buildConfigField("boolean", "HAS_ACCESSIBILITY", "false")
            buildConfigField("boolean", "HAS_NOTIFICATION_DOTS", "false")
        }
        create("completo") {
            dimension = "versao"
            versionNameSuffix = "-completo"
            buildConfigField("boolean", "HAS_ACCESSIBILITY", "true")
            buildConfigField("boolean", "HAS_NOTIFICATION_DOTS", "true")
        }
    }

    signingConfigs {
        // Chave de debug fixa, guardada no repositório. Assim todo APK gerado pelo
        // GitHub Actions tem a mesma assinatura e instala por cima da versão anterior
        // (sem precisar desinstalar e perder as configurações).
        getByName("debug") {
            storeFile = file("afrodite-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.datastore.preferences)

    testImplementation(libs.junit)
}
