plugins { id("com.android.application") }
android {
 namespace = "com.harmotube.android"
 compileSdk = 37
 defaultConfig { ndk { abiFilters += "arm64-v8a" } }
 buildFeatures { buildConfig = true }
 defaultConfig { applicationId = "app.geckotube.android"; minSdk = 30; targetSdk = 36; versionCode = 1; versionName = "0.1.0-beta.1"; buildConfigField("boolean", "ENABLE_NATIVE_PLAYBACK", "true") }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
// Isolated prototype: retain Components 158 APIs; explicitly replace its Gecko 158 runtime.
configurations.configureEach { exclude(group="org.mozilla.geckoview",module="geckoview-omni") }
dependencies {
 implementation("org.mozilla.geckoview:geckoview-nightly-omni:160.0.20261022084508")
 implementation("androidx.media3:media3-exoplayer:1.8.0")
 implementation("androidx.media3:media3-ui:1.8.0")
 implementation("androidx.media3:media3-datasource-okhttp:1.8.0")
 implementation("dnsjava:dnsjava:3.6.3")
 implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.2.0")
 val mozillaVersion = "158.0.2"
 implementation("org.mozilla.components:browser-engine-gecko:$mozillaVersion")
 implementation("org.mozilla.components:browser-state:$mozillaVersion")
 implementation("org.mozilla.components:feature-session:$mozillaVersion")
 implementation("org.mozilla.components:ui-widgets:$mozillaVersion")
 implementation("org.mozilla.components:feature-media:$mozillaVersion")
 implementation("org.mozilla.components:concept-engine:$mozillaVersion")
 implementation("org.mozilla.components:lib-state:$mozillaVersion")
 implementation("org.mozilla.components:concept-base:$mozillaVersion")
 implementation("org.mozilla.components:support-base:$mozillaVersion")
 implementation("androidx.activity:activity:1.13.0")
 implementation("androidx.appcompat:appcompat:1.7.1")
 testImplementation("junit:junit:4.13.2")
 testImplementation("org.json:json:20250517")
}
