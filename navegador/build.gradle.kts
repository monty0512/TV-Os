import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.jhonatan.navegador"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.jhonatan.navegador"
        minSdk = 29 // Android 10: MiTV-MOOQ0
        targetSdk = 34
        versionCode = 3
        versionName = "0.2.1"
        testInstrumentationRunner = "com.jhonatan.navegador.Recorrido"
        resourceConfigurations += listOf("es")
    }

    // La misma clave que TV-Os: keystore.properties si existe; si no, la de depuración del equipo.
    val keystoreFile = rootProject.file("keystore.properties")
    val keystore = Properties().apply { if (keystoreFile.exists()) keystoreFile.inputStream().use { load(it) } }
    signingConfigs {
        if (keystoreFile.exists()) {
            create("tvos") {
                storeFile = rootProject.file(keystore.getProperty("storeFile"))
                storePassword = keystore.getProperty("storePassword")
                keyAlias = keystore.getProperty("keyAlias")
                keyPassword = keystore.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("tvos") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { buildConfig = true }
}

dependencies {
    // Sin Compose: en un TV con poca memoria, la interfaz usa vistas de Android.
    implementation("androidx.webkit:webkit:1.12.1")
    // Solo para el código QR de "Escribir desde el celular".
    implementation("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
}
