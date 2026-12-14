plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    
}
android {
    namespace = "io.github.zzeehhqo59.yt.core.settings"
    compileSdk = libs.versions.compileSdk.get().toInt()
    defaultConfig { minSdk = libs.versions.minSdk.get().toInt() }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    
}
kotlin { jvmToolchain(17) }
dependencies {
    
    implementation(libs.datastore.preferences)
    implementation(libs.coroutines.core)
    implementation(project(":core:diagnostics"))
    testImplementation(libs.junit)
}
