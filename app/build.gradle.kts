plugins {
    id("com.google.devtools.ksp") version "2.3.16"
    id("com.android.application") version "9.5.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
}

android {
    if (providers.gradleProperty("fixtureSender").isPresent && providers.gradleProperty("isolatedChecks").isPresent) {
        sourceSets["androidTest"].apply {
            java.directories.add("src/sender/java")
            kotlin.directories.add("src/sender/kotlin")
            manifest.srcFile("src/sender/AndroidManifest.xml")
        }
    }
    namespace = "me.baumian.stickler"
    compileSdk = 37
    defaultConfig {
        applicationId = "me.baumian.stickler"
        minSdk = 29
        targetSdk = 37
        versionCode = 2
        versionName = "0.1.0-beta.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    val releaseSigning = providers.environmentVariable("STICKLER_STORE_PASSWORD").orNull?.let { password ->
        signingConfigs.create("release") {
            storeFile = file(providers.environmentVariable("STICKLER_KEYSTORE")
                .getOrElse("${System.getProperty("user.home")}/.android/stickler/release.p12"))
            storeType = "PKCS12"
            storePassword = password
            keyAlias = "stickler"
            keyPassword = password
        }
    }
    buildTypes {
        release {
            signingConfig = releaseSigning
        }
        debug {
            applicationIdSuffix = if (providers.gradleProperty("isolatedChecks").isPresent) ".checks" else ".debug"
        }
    }
    buildFeatures { compose = true }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation("com.google.ai.edge.litert:litert:2.5.0")
    implementation("androidx.room:room-runtime:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    implementation("androidx.datastore:datastore-preferences:1.3.0")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.compose.material3:material3:1.5.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
}

// Inspect the signed files on disk without rebuilding them or loading signing credentials.
val releaseTools = buildscript.configurations.getByName("classpath")
val sdkDirectory = androidComponents.sdkComponents.sdkDirectory
tasks.register<Exec>("verifyReleaseArtifacts") {
    group = "verification"
    dependsOn("lintRelease")
    val config = android.defaultConfig
    val buildTools = sdkDirectory.get().dir("build-tools/${android.buildToolsVersion}")
    commandLine(
        "${System.getProperty("java.home")}/bin/java", "-cp", releaseTools.asPath,
        rootProject.file("scripts/VerifyRelease.java"), buildTools.asFile,
        layout.buildDirectory.dir("outputs").get().asFile,
        config.applicationId!!, config.versionName!!, config.versionCode!!
    )
}
