plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}
android {
    namespace = "io.github.zzeehhqo59.yt"
    compileSdk = libs.versions.compileSdk.get().toInt()
    defaultConfig {
        applicationId = "io.github.zzeehhqo59.yt"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 32
        versionName = "0.10.0"
        buildConfigField("String", "EXTRACTOR_VERSION", "\"${libs.versions.newpipe.get()}\"")
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
        }
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
}
kotlin { jvmToolchain(17) }
dependencies {
    implementation(project(":engine:recommendation"))
    implementation(project(":core:cache"))
    implementation(libs.coil.compose)
    implementation(libs.okhttp)
    implementation("androidx.media3:media3-session:${libs.versions.media3.get()}")
    implementation(libs.media3.ui)
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    coreLibraryDesugaring(libs.desugar.nio)
    implementation(project(":core:model"))
    implementation(project(":core:database"))
    implementation(project(":engine:extractor-api"))
    implementation(project(":engine:extractor-newpipe"))
    implementation(project(":feature:search"))
    implementation(project(":feature:watch"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.ktx)
    implementation(libs.coroutines.core)
    implementation(project(":designsystem"))
    implementation(project(":core:diagnostics"))
    implementation(project(":core:settings"))
    implementation(project(":feature:home"))
    implementation(project(":feature:shorts"))
    implementation(project(":feature:subscriptions"))
    implementation(project(":feature:profile"))
    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")
}
