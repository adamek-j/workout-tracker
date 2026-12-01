plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.kapt")
}

android {
    namespace = "com.adamekj.workouttracker.mobile"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.adamekj.workouttracker.mobile"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/webAssets"))
}

kapt {
    arguments {
        arg("room.schemaLocation", "$projectDir/schemas")
    }
}

// Every APK contains a fresh Vite bundle, including the offline exercise catalog.
val frontendDirectory = rootProject.projectDir.resolve("../frontend")
val buildWeb by tasks.registering(Exec::class) {
    workingDir(frontendDirectory)
    val npm = if (System.getProperty("os.name").startsWith("Windows")) "npm.cmd" else "npm"
    commandLine(npm, "run", "build")
    inputs.dir(frontendDirectory.resolve("src"))
    inputs.file(frontendDirectory.resolve("index.html"))
    inputs.file(frontendDirectory.resolve("vite.config.ts"))
    inputs.file(frontendDirectory.resolve("package.json"))
    inputs.file(frontendDirectory.resolve("package-lock.json"))
    inputs.files(fileTree(frontendDirectory) { include("tsconfig*.json") })
    inputs.dir(frontendDirectory.resolve("public"))
    outputs.dir(frontendDirectory.resolve("dist"))
}
val syncWeb by tasks.registering(Sync::class) {
    dependsOn(buildWeb)
    from(frontendDirectory.resolve("dist"))
    into(layout.buildDirectory.dir("generated/webAssets/web"))
}
tasks.named("preBuild") { dependsOn(syncWeb) }

dependencies {
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.room:room-ktx:2.7.2")
    kapt("androidx.room:room-compiler:2.7.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.1")
}
