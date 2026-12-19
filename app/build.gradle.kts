import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// Misma firma que RetroColección (keystore/, nunca se sube): las versiones nuevas se instalan encima sin perder datos.
val firmaProps = Properties().apply {
    val f = rootProject.file("keystore/firma.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "es.listacompra"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "es.listacompra"
        minSdk = 26
        targetSdk = 37
        versionCode = 4
        versionName = "0.3.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("boolean", "DEMO", "false")
    }

    signingConfigs {
        if (firmaProps.isNotEmpty()) {
            create("propia") {
                storeFile = rootProject.file(firmaProps.getProperty("storeFile"))
                storePassword = firmaProps.getProperty("storePassword")
                keyAlias = firmaProps.getProperty("keyAlias")
                keyPassword = firmaProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        // Variante con datos inventados para las capturas del portafolio: se instala aparte (otro paquete y nombre)
        create("demo") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".demo"
            resValue("string", "app_name", "ListaCompra demo")
            buildConfigField("boolean", "DEMO", "true")
            matchingFallbacks += listOf("debug")
        }
        release {
            isMinifyEnabled = false
            ndk { abiFilters += setOf("arm64-v8a", "armeabi-v7a") }
            signingConfig = signingConfigs.findByName("propia") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    packaging {
        resources {
            excludes += setOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")

    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.navigation:navigation-compose:2.10.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")

    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    // Sincronización en segundo plano con el servidor de casa
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    // Escáner de documentos de Google: recorta el ticket o la hoja de la lista (sin permiso de cámara)
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0")
    // Lector de QR de Google para emparejar con el servidor (sin permiso de cámara)
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    // Leer el QR del servidor desde una foto de la galería (emparejar sin otra pantalla)
    implementation("com.google.android.gms:play-services-mlkit-barcode-scanning:18.3.1")
    // Texto de los tickets en el propio móvil, sin internet (cuando no se llega al servidor)
    implementation("com.google.mlkit:text-recognition:16.0.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20260814")
}
