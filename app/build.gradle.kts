import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("multiplatform")
    kotlin("plugin.compose")
    id("org.jetbrains.compose")
    id("com.android.application")
}

kotlin {
    androidTarget { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
    jvm("desktop") { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
        }
        commonTest.dependencies { implementation(kotlin("test")) }
        androidMain.get().kotlin.srcDir("src/nativoMain/kotlin")
        androidMain.dependencies {
            implementation("androidx.activity:activity-compose:1.10.1")
            implementation("androidx.core:core-ktx:1.16.0")
            implementation("com.google.oboe:oboe:1.9.3")
        }
        val desktopMain by getting {
            kotlin.srcDir("src/nativoMain/kotlin")
            dependencies { implementation(compose.desktop.currentOs) }
        }
    }
}

// Para comprobar que la app se actualiza sola, se arma también como si fuera una versión anterior.
val versionDePrueba = findProperty("versionDePrueba") as String?

compose.resources { packageOfResClass = "cl.kadmiel.auroralab.recursos" }

android {
    namespace = "cl.kadmiel.auroralab"
    compileSdk = 35
    defaultConfig {
        applicationId = "cl.kadmiel.auroralab"
        minSdk = 28
        targetSdk = 35
        versionCode = if (versionDePrueba != null) 1 else 15
        versionName = versionDePrueba ?: "0.8.2"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        externalNativeBuild {
            cmake { arguments += listOf("-DANDROID_STL=c++_shared", "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON") }
        }
    }
    buildFeatures { prefab = true; buildConfig = true }
    externalNativeBuild { cmake { path = file("src/androidMain/cpp/CMakeLists.txt") } }
    signingConfigs {
        // Clave pública solo para las versiones de prueba: permite actualizar sin
        // desinstalar. La versión final usará una clave privada y otro identificador.
        create("prueba") {
            storeFile = rootProject.file("gradle/prueba.jks")
            storePassword = "android"; keyAlias = "prueba"; keyPassword = "android"
        }
    }
    buildTypes {
        create("prueba") {
            initWith(getByName("release"))
            applicationIdSuffix = ".prueba"
            versionNameSuffix = "-prueba"
            signingConfig = signingConfigs.getByName("prueba")
            isMinifyEnabled = false
            matchingFallbacks += "release"
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    // Que nada use algo que no exista en el Android más antiguo que se promete.
    lint { checkOnly += "NewApi"; abortOnError = true }
}

compose.desktop {
    application {
        mainClass = "cl.kadmiel.auroralab.EscritorioKt"
        jvmArgs += listOf("-Xmx1g", "-Dauroralab.version=${android.defaultConfig.versionName}")
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Deb)
            packageName = "AuroraLab"
            packageVersion = android.defaultConfig.versionName
            description = "Estudio de música libre"
            copyright = "Copyright 2026 Kadmiel Software. GPL-3.0"
            vendor = "Kadmiel Software"
            licenseFile = rootProject.file("LICENSE")
            modules("java.desktop", "jdk.unsupported", "jdk.crypto.ec")
            windows { iconFile = file("src/desktopMain/icono/auroralab.ico"); menu = true; shortcut = true; menuGroup = "AuroraLab"; perUserInstall = true; upgradeUuid = "7c0f3e0e-5a0b-4c86-9a5e-6d2f0c9b1a77" }
            linux { iconFile = file("src/desktopMain/icono/auroralab.png"); packageName = "auroralab"; menuGroup = "AudioVideo"; appCategory = "sound"; debMaintainer = "gbrss@users.noreply.github.com" }
        }
    }
}

tasks.register<JavaExec>("capturas") {
    description = "Dibuja la interfaz en docs/ sin teléfono."
    val d = kotlin.targets.getByName("desktop").compilations.getByName("main")
    dependsOn(d.compileTaskProvider, "desktopProcessResources")
    classpath = files(d.output.allOutputs, d.runtimeDependencyFiles)
    mainClass.set("cl.kadmiel.auroralab.CapturaKt")
    args(rootProject.file("docs").path, rootProject.file("herramientas/prueba.mid").path, "build/idiomas")
}
