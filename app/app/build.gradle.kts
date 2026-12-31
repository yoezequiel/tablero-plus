import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.yoezequiel.moto"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.yoezequiel.moto"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
    }
    // La clave de firma vive fuera del repositorio. Con la misma clave, una
    // versión nueva se instala encima de la anterior sin borrar los datos.
    val keyFile = file(System.getProperty("user.home") + "/.android-keys/tableroplus/signing.properties")
    if (keyFile.exists()) {
        val key = Properties().apply { keyFile.inputStream().use { load(it) } }
        val own = signingConfigs.create("own") {
            storeFile = file(key.getProperty("storeFile"))
            storePassword = key.getProperty("password")
            keyAlias = key.getProperty("alias")
            keyPassword = key.getProperty("password")
        }
        buildTypes.all { signingConfig = own }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
