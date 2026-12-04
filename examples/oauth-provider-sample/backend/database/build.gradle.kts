plugins {
    id("org.jetbrains.kotlin.jvm")
    alias(libs.plugins.ksp)
    alias(libs.plugins.viaduct.module)
}
dependencies {
    implementation(project(":common"))
    implementation("com.airbnb.viaduct:api:${libs.versions.viaduct.get()}")
    implementation("dev.viaduct.persistence:runtime:${providers.gradleProperty("persistenceVersion").get()}")
}
