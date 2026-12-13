plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.kapt)
}
android {
    namespace = "io.github.zzeehhqo59.yt.core.database"
    compileSdk = libs.versions.compileSdk.get().toInt()
    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { jvmToolchain(17) }
kapt {
    arguments { arg("room.schemaLocation", file("schemas").absolutePath) }
}
dependencies {
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    kapt(libs.room.compiler)
    implementation(libs.coroutines.core)
    implementation(project(":core:model"))
    implementation(project(":core:diagnostics"))
    testImplementation(libs.junit)
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
}

// Both kapt variants export the same versioned Room schema. Avoid concurrent writes.
tasks.matching { it.name == "kaptReleaseKotlin" }.configureEach {
    mustRunAfter(tasks.matching { it.name == "kaptDebugKotlin" })
}
