import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.kotlinCompose)
}

// Host del backend de desarrollo, propio de cada equipo — ver local.properties.example. Nunca
// se fija en un archivo versionado; si falta la clave, cae al alias del emulador Android.
val localProperties = Properties().apply {
    val archivo = rootProject.file("local.properties")
    if (archivo.exists()) archivo.inputStream().use { load(it) }
}
val devServerHost: String = localProperties.getProperty("dev.server.host", "10.0.2.2")

// Override opcional, solo debug: URL completa (con esquema y ruta, ej. un túnel
// "https://xxx.trycloudflare.com/api") que reemplaza a devServerHost tal cual, sin recomponerla.
// Vacía por defecto — NetworkConfigAndroid cae al comportamiento de siempre (devServerHost) si
// no está presente en local.properties.
val devApiUrl: String = localProperties.getProperty("dev.api.url", "")

// URL HTTPS del backend para un build de release real — nunca un literal en código ni un
// fallback a la IP de desarrollo. Se pasa por propiedad de Gradle o variable de entorno (CI),
// vacía por defecto: NetworkConfigAndroid trata "vacía" como "no configurada" (ver esa clase).
val releaseApiBaseUrl: String =
    (project.findProperty("releaseApiBaseUrl") as String?) ?: System.getenv("RELEASE_API_BASE_URL") ?: ""

android {
    namespace = "pe.edu.upeu.acopioleche"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "pe.edu.upeu.acopioleche"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "2.0.0-exploratorio"

        buildConfigField("String", "DEV_SERVER_HOST", "\"$devServerHost\"")
        buildConfigField("String", "DEV_API_URL", "\"$devApiUrl\"")
        buildConfigField("String", "RELEASE_API_BASE_URL", "\"$releaseApiBaseUrl\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":shared"))

    implementation(platform(libs.androidx.compose.bom))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    // Mapa (Fase mapas): mismo proveedor que la web (OSM, sin API key), pero con MapView nativo
    // en vez de un WebView+Leaflet — cachea en disco los mosaicos ya vistos sin conexión, algo
    // que un WebView no puede hacer, y es más apropiado en zona rural con conectividad intermitente.
    implementation(libs.osmdroid.android)
    // Solo para el botón "Usar mi ubicación" (una lectura puntual bajo pedido del usuario), no
    // para tracking en segundo plano.
    implementation(libs.play.services.location)

    // Bajada periódica en segundo plano (Fase 3, RNF-03): solo corre con red, sobrevive a que el
    // proceso muera — WorkManager, no un simple coroutine/timer en memoria.
    implementation(libs.androidx.work.runtime.ktx)

    // OCR del ticket de lactoescan (Fase 4): modelo Latin embebido en el APK, no el artefacto de
    // Play Services que descarga el modelo la primera vez — funciona offline desde el inicio.
    implementation(libs.mlkit.text.recognition)

    testImplementation("junit:junit:4.13.2")
}
