plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    
}
android {
    namespace = "io.github.zzeehhqo59.yt.engine.playback"
    compileSdk = libs.versions.compileSdk.get().toInt()
    defaultConfig { minSdk = libs.versions.minSdk.get().toInt() }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    
}
kotlin { jvmToolchain(17) }
dependencies {
    implementation(project(":core:model"))
    api(libs.media3.exoplayer)
    implementation(libs.media3.hls)
    implementation(libs.media3.dash)
    implementation("androidx.media3:media3-database:${libs.versions.media3.get()}")
    implementation(libs.coroutines.core)
    testImplementation(libs.junit)
}
