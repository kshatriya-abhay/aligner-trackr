// The Wear OS app: today's timer on the watch, on its own or with the phone app (:app).
plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
}

android {
  namespace = "io.github.kshatriyaabhay.alignertrackr.wear"
  compileSdk {
    version = release(37) { minorApiLevel = 2 }
  }
  defaultConfig {
    // The phone app's id, on purpose: the two can only talk with the same id, signed by the same key.
    applicationId = "io.github.kshatriyaabhay.alignertrackr"
    minSdk = 30
    targetSdk = 36
    versionCode = providers.gradleProperty("app.versionCode").get().toInt()
    versionName = providers.gradleProperty("app.versionName").get()
  }

  buildTypes {
    // As the phone app's: unsigned until release/release.sh, and a smoke build that pairs with the phone's.
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
    }
    create("smoke") {
      initWith(getByName("release"))
      applicationIdSuffix = ".smoke"
      versionNameSuffix = "-smoke"
      signingConfig = signingConfigs.getByName("debug")
      matchingFallbacks += listOf("release")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    buildConfig = false
  }
  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  implementation(project(":shared"))
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.play.services.wearable)
  constraints {
    // Play services asks for a Fragment from 2018, which breaks permission requests.
    implementation(libs.androidx.fragment)
  }
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.wear)
  implementation(libs.androidx.wear.compose.material3)
  implementation(libs.androidx.wear.compose.foundation)
  implementation(libs.androidx.wear.ongoing)
}
