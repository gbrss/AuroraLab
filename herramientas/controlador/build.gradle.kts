// Controlador MIDI virtual: solo sirve para probar la entrada MIDI de AuroraLab sin un equipo real.
plugins { id("com.android.application") }

android {
    namespace = "cl.kadmiel.controlador"
    compileSdk = 35
    defaultConfig { applicationId = "cl.kadmiel.controlador"; minSdk = 26; targetSdk = 35; versionCode = 1; versionName = "1" }
}
