plugins { alias(libs.plugins.kotlin.jvm) }
kotlin { jvmToolchain(17) }
dependencies {
    implementation(project(":engine:extractor-api"))
    implementation(project(":core:model"))
    implementation(libs.coroutines.core)
    implementation(libs.newpipe.extractor)
    implementation(libs.okhttp)
    testImplementation(libs.junit)
}
