import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Datos de la clave de subida: se leen de keystore.properties (local, NO se sube a GitHub)
// o de variables de entorno (GitHub Actions). Ver play-store/LEEME_PLAY_STORE.md
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun secret(key: String, env: String): String? =
    (keystoreProps.getProperty(key) ?: System.getenv(env))?.takeIf { it.isNotBlank() }

// IDs de AdMob. Si no hay datos reales se usan los IDs de PRUEBA de Google (anuncios de prueba).
// Para publicar, define admobAppId y admobBannerId en keystore.properties o como secretos de GitHub.
val admobTestApp = "ca-app-pub-3940256099942544~3347511713"
val admobTestBanner = "ca-app-pub-3940256099942544/9214589741"
val admobAppId = secret("admobAppId", "ADMOB_APP_ID")
val admobBannerId = secret("admobBannerId", "ADMOB_BANNER_ID")

android {
    namespace = "com.pasitos.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.pasitos.app"
        minSdk = 29
        targetSdk = 36
        versionCode = 9
        versionName = "6.0"
        manifestPlaceholders["admobAppId"] = admobAppId ?: admobTestApp
        buildConfigField("String", "ADMOB_BANNER_ID", "\"${admobBannerId ?: admobTestBanner}\"")
    }

    signingConfigs {
        // Solo para builds de depuracion (APK de pruebas)
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // Clave de subida para Google Play (solo se configura si hay datos disponibles)
        create("release") {
            val path = secret("storeFile", "KEYSTORE_PATH")
            if (path != null) {
                storeFile = rootProject.file(path)
                storePassword = secret("storePassword", "KEYSTORE_PASSWORD")
                keyAlias = secret("keyAlias", "KEY_ALIAS")
                keyPassword = secret("keyPassword", "KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (admobAppId == null || admobBannerId == null)
                println("ADVERTENCIA: build release con IDs de PRUEBA de AdMob. Define admobAppId y admobBannerId antes de publicar.")
            val rel = signingConfigs.getByName("release")
            if (rel.storeFile != null) signingConfig = rel
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.05.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.0")
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    // Anuncios (AdMob) y formulario de consentimiento (UMP)
    implementation("com.google.android.gms:play-services-ads:25.2.0")
    implementation("com.google.android.ump:user-messaging-platform:3.2.0")
    // Compra Premium (Google Play Billing)
    implementation("com.android.billingclient:billing-ktx:8.0.0")
}
