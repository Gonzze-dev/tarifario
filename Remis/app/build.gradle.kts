import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Datos de firma de la versión para tus viejos. El archivo no va al repositorio.
val firma = Properties().apply {
    val archivo = rootProject.file("keystore.properties")
    if (archivo.exists()) archivo.inputStream().use { load(it) }
}

android {
    namespace = "com.remis.taximetro"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.remis.taximetro"
        minSdk = 24
        targetSdk = 36
        // En cada versión nueva: subir los dos. versionName es el que se compara con la etiqueta de GitHub (v1.0).
        versionCode = 5
        versionName = "1.3"
    }

    signingConfigs {
        if (!firma.isEmpty) {
            create("release") {
                storeFile = file(firma.getProperty("storeFile"))
                storePassword = firma.getProperty("storePassword")
                keyAlias = firma.getProperty("keyAlias")
                keyPassword = firma.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // La versión de prueba se instala aparte, sin pisar la de uso diario.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-prueba"
            resValue("string", "app_name", "Remis (prueba)")
        }
        release {
            isMinifyEnabled = false
            resValue("string", "app_name", "Remis")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        resValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.osmdroid)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
}
