// What the phone and the watch app have in common: time math, and what they send each other. Plain
// Kotlin, no Android.
plugins {
  alias(libs.plugins.kotlin.jvm)
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  testImplementation(libs.junit)
}
