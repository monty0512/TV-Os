import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.jhonatan.tvos"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.jhonatan.tvos"
        minSdk = 29 // Android 10: MiTV-MOOQ0
        targetSdk = 34
        versionCode = 27
        versionName = "1.6.0"
        resourceConfigurations += listOf("es", "en")
    }

    // Una variante por televisor. Cada una es un APK aparte (Build Variant: mitvRelease o kalleyRelease).
    flavorDimensions += "device"
    productFlavors {
        // Xiaomi MiTV-MOOQ0 (Android 10): la v1.0.0 verificada. Mismo applicationId de siempre.
        create("mitv") {
            dimension = "device"
            buildConfigField("String", "DEVICE", "\"mitv\"")
            // Pantalla de imagen del MiTV (encontrada con dumpsys).
            buildConfigField("String", "PICTURE_SETTINGS_ACTION", "\"com.mitv.settings.PICTURE_SETTINGS\"")
            // El Inicio del sistema ya es TV-Os: la pulsación corta usa la acción global de Inicio.
            buildConfigField("boolean", "HOME_KEY_OPENS_TVOS", "false")
        }
        // Kalley con Google TV. Pendiente del diagnóstico en la TV real (modelo, RAM, acciones del fabricante).
        create("kalley") {
            dimension = "device"
            applicationIdSuffix = ".kalley"
            versionNameSuffix = "-kalley"
            buildConfigField("String", "DEVICE", "\"kalley\"")
            // Sin acción de imagen conocida: abre los Ajustes generales.
            buildConfigField("String", "PICTURE_SETTINGS_ACTION", "\"\"")
            // Google TV devuelve Inicio a su propio launcher: la pulsación corta abre TV-Os directamente.
            buildConfigField("boolean", "HOME_KEY_OPENS_TVOS", "true")
        }
    }

    // Clave propia (v1.0): keystore.properties en la raíz del repositorio, fuera de git.
    // Sin ese archivo se firma con la clave de depuración de Android Studio, como hasta la v0.4.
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
            // R8 reduce memoria y arranque; imprescindible en un dispositivo low-RAM.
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
    kotlinOptions {
        jvmTarget = "17"
    }
    testOptions {
        unitTests {
            // Las pantallas se prueban en el equipo, sin televisor.
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "2g"
                it.maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 3)
                // Cada clase en su proceso: los perfiles guardados no pasan de una prueba a otra.
                it.setForkEvery(1)
                // Robolectric baja Android de aquí; se puede cambiar con -Probolectric.repo=…
                providers.gradleProperty("robolectric.repo").orNull?.let { url -> it.systemProperty("robolectric.dependency.repo.url", url) }
            }
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    // Solo para dibujar el código QR para enviar una foto desde el celular.
    implementation("com.google.zxing:core:3.5.3")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation(platform("androidx.compose:compose-bom:2024.09.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
