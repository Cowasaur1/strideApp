import java.util.Properties

plugins {
    id("com.android.application")
}

val local = Properties().apply {
    val config = rootProject.file("local.properties")
    if (config.isFile) config.inputStream().use { load(it) }
}

android {
    namespace = "local.console.switcher"
    compileSdk = 34
    compileSdkExtension = 12

    defaultConfig {
        minSdk = 25
        targetSdk = 25
        versionCode = 19
        versionName = "1.18"
    }

    // Local compatibility files are tied to one Peloton deployment.
    providers.gradleProperty("pelotonAssets").orNull?.let {
        sourceSets.getByName("main").assets.srcDir(it)
    }

    signingConfigs {
        val key = local.getProperty("switcher.keystore") ?: local.getProperty("stride.keystore")
        if (!key.isNullOrBlank()) {
            val prefix = if (local.containsKey("switcher.keystore")) "switcher" else "stride"
            create("release") {
                storeFile = file(key)
                storePassword = local.getProperty("$prefix.keystore.password")
                keyAlias = local.getProperty("$prefix.key.alias", "stride")
                keyPassword = local.getProperty("$prefix.key.password")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    lint {
        // Android 7.1.2 console only. This is a sideloaded app.
        disable += "ExpiredTargetSdkVersion"
    }
}

dependencies {
    implementation("com.tananaev:adblib:1.3")
}
