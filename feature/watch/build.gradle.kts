plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}
android {
    namespace = "io.github.zzeehhqo59.yt.feature.watch"
    compileSdk = libs.versions.compileSdk.get().toInt()
    defaultConfig { minSdk = libs.versions.minSdk.get().toInt() }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}
kotlin { jvmToolchain(17) }
dependencies {
    testImplementation(libs.junit)
    implementation(project(":engine:recommendation"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.lifecycle.viewmodel.ktx)
    implementation(libs.coroutines.core)
    api(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation(libs.coil.compose)
    implementation(project(":designsystem"))
    implementation(project(":core:model"))
    implementation(project(":core:database"))
    api(project(":core:settings"))
    implementation(project(":core:diagnostics"))
    implementation(project(":engine:extractor-api"))
    implementation(project(":engine:playback"))
}
