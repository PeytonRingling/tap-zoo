plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }
android {
  namespace = "com.peyton.toddlergame"
  compileSdk = 35
  // Release label = versionName ("14.9" = Tap Zoo v14.9). Bump with -Pvc/-Pvn (tools/release.sh) and update these defaults in the
  // same commit. versionCode history: 1 = every build up to v8, 2 = v9 (first build with the GitHub updater), 3 = the local
  // "10-preview" APK, 4 = v10, 19 = v14.2, 20 = v14.3, 21 = v14.4, 22 = v14.5, 23 = v14.6, 24 = v14.7, 25 = v14.8, 26 = v14.9.
  defaultConfig { applicationId = "com.peyton.toddlergame"; minSdk = 26; targetSdk = 35
    versionCode = (findProperty("vc") as String?)?.toInt() ?: 26; versionName = (findProperty("vn") as String?) ?: "14.9" }
  // Android's default debug directory can differ from the restored keystore on hosted runners.
  System.getenv("TAP_ZOO_SIGNING_FILE")?.let { restored ->
    val verified = signingConfigs.create("verified") {
      storeFile = file(restored).also { require(it.isFile) { "Missing restored signing file" } }
      keyAlias = "androiddebugkey"
      storePassword = "android"
      keyPassword = "android"
    }
    buildTypes.getByName("debug").signingConfig = verified
  }
  buildFeatures { compose = true }
  compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
  kotlinOptions { jvmTarget = "17" }
  lint { abortOnError = false }
  // Animal voice clips live in the PRIVATE submodule PeytonRingling/tap-zoo-sounds at <repo>/sounds (res/raw/animal_*.ogg).
  // If the submodule is absent/empty (public clone), this dir simply contributes nothing and AnimalSounds falls back to
  // the synthesized voices. Resources are looked up by name at runtime, so nothing references R.raw.animal_*.
  sourceSets["main"].res.srcDir(System.getenv("TAP_ZOO_VOICES") ?: rootProject.file("sounds/res"))
  testOptions { unitTests { isIncludeAndroidResources = true; all { it.systemProperty("roborazzi.test.record", "true"); it.maxHeapSize = "3g" } } }
}
// Robolectric/Compose tests need ui-test-manifest (debugImplementation only), so they only run on the debug variant.
// Without this, `./gradlew test` also runs testReleaseUnitTest, which fails with "Unable to resolve activity ... ComponentActivity".
androidComponents { beforeVariants(selector().withBuildType("release")) { it.enableUnitTest = false } }
// Kotlin 2's compiler would skip redrawing when a screen gets the same model object again. The models here are plain objects that change in
// place, so that stays off: screens redraw exactly when they did before.
composeCompiler { featureFlags = setOf(org.jetbrains.kotlin.compose.compiler.gradle.ComposeFeatureFlag.StrongSkipping.disabled()) }
dependencies {
  // the newest versions that build against platform 35; Compose 1.10, activity 1.11 and core 1.17 need 36
  implementation(platform("androidx.compose:compose-bom:2025.11.01"))
  implementation("androidx.compose.ui:ui")
  implementation("androidx.compose.foundation:foundation")
  implementation("androidx.activity:activity-compose:1.10.1")
  implementation("androidx.core:core-ktx:1.16.0")
  implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
  implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
  testImplementation("junit:junit:4.13.2")
  testImplementation("org.robolectric:robolectric:4.13")
  testImplementation("io.github.takahirom.roborazzi:roborazzi:1.26.0")
  testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.26.0")
  testImplementation("androidx.compose.ui:ui-test-junit4")
  debugImplementation("androidx.compose.ui:ui-test-manifest")
}
