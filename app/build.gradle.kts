plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
}

android {
  namespace = "casa.nerds.homie"
  compileSdk {
    version = release(37) { minorApiLevel = 2 }
  }
  defaultConfig {
    // The GitHub repository whose releases the updater follows.
    buildConfigField("String", "REPO", "\"aslafy-z/homie-dns\"")
    applicationId = "casa.nerds.homie"
    minSdk = 26
    targetSdk = 37
    // CI sets these from the tag; local builds stay at 1 / "dev".
    versionCode = providers.environmentVariable("HOMIE_VERSION_CODE").orNull?.toInt() ?: 1
    versionName = providers.environmentVariable("HOMIE_VERSION_NAME").orNull ?: "dev"
  }

  // The release key comes from the environment (CI secrets). Without it every build, local or CI,
  // is signed with the repository's debug key (public password), so each one installs over the
  // last and the in-app updater can replace it.
  val keystore = providers.environmentVariable("HOMIE_KEYSTORE").orNull
  signingConfigs {
    getByName("debug") {
      storeFile = rootProject.file("dev/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
    if (keystore != null) {
      create("release") {
        storeFile = file(keystore)
        storePassword = providers.environmentVariable("HOMIE_KEYSTORE_PASSWORD").get()
        keyAlias = providers.environmentVariable("HOMIE_KEY_ALIAS").get()
        keyPassword = providers.environmentVariable("HOMIE_KEY_PASSWORD").get()
      }
    }
  }

  buildTypes {
    debug {
      // Installs beside a release build; only one VPN runs at a time anyway.
      applicationIdSuffix = ".debug"
      resValue("string", "app_name", "Homie DNS (debug)")
    }
    release {
      signingConfig = signingConfigs.getByName(if (keystore != null) "release" else "debug")
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      resValue("string", "app_name", "Homie DNS")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  androidResources { localeFilters += "en" }
  buildFeatures {
    compose = true
    aidl = false
    buildConfig = true
    resValues = true
    shaders = false
  }
  packaging {
    resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.foundation)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.tv.material)
  // Installs the baseline profiles Compose ships, so a sideloaded APK runs precompiled.
  implementation(libs.androidx.profileinstaller)
  implementation(libs.androidx.compose.ui.tooling.preview)
  debugImplementation(libs.androidx.compose.ui.tooling)

  testImplementation(libs.junit)
  // Android's org.json, for the JVM tests of the update manifest.
  testImplementation(libs.json)
}
