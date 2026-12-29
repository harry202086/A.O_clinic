import java.util.Properties
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import org.gradle.api.tasks.testing.Test

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
    alias(libs.plugins.hilt)
}

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localProperties.load(localPropertiesFile.inputStream())
}

val keystorePropsFile = file("C:/Users/denti/keystores/keystore.properties")
val keystoreProperties = Properties()
if (keystorePropsFile.exists()) {
    keystorePropsFile.inputStream().use { keystoreProperties.load(it) }
}

val releaseGuardErrorMessage: String? = run {
    if (!keystorePropsFile.exists()) {
        return@run "Release signing is not configured. keystore.properties does not exist at C:\\Users\\denti\\keystores\\keystore.properties."
    }

    val sFile = keystoreProperties.getProperty("storeFile")
    val sPass = keystoreProperties.getProperty("storePassword")
    val kAlias = keystoreProperties.getProperty("keyAlias")
    val kPass = keystoreProperties.getProperty("keyPassword")

    if (sFile.isNullOrBlank() || sPass.isNullOrBlank() || kAlias.isNullOrBlank() || kPass.isNullOrBlank()) {
        return@run "Release signing is not configured. Set storeFile, storePassword, keyAlias and keyPassword in keystore.properties."
    }

    val storeFileObj = file(sFile)
    if (!storeFileObj.exists()) {
        return@run "Release signing is not configured. Keystore file does not exist: $sFile"
    }

    val storeFileCanonical = storeFileObj.canonicalFile
    val userHome = System.getProperty("user.home") ?: ""
    val userProfile = System.getenv("USERPROFILE") ?: userHome
    val debugKeystoreFile1 = file("$userHome/.android/debug.keystore")
    val debugKeystoreFile2 = file("$userProfile/.android/debug.keystore")
    val debugKeystoreCanonical = when {
        debugKeystoreFile1.exists() -> debugKeystoreFile1.canonicalFile
        debugKeystoreFile2.exists() -> debugKeystoreFile2.canonicalFile
        else -> null
    }

    // Check a: RELEASE_STORE_FILE resolves to the debug keystore
    if ((debugKeystoreCanonical != null && storeFileCanonical == debugKeystoreCanonical) ||
        storeFileCanonical.absolutePath.equals(debugKeystoreFile1.absolutePath, ignoreCase = true) ||
        storeFileCanonical.absolutePath.equals(debugKeystoreFile2.absolutePath, ignoreCase = true) ||
        storeFileCanonical.name.equals("debug.keystore", ignoreCase = true)
    ) {
        return@run "Release signing is not configured. RELEASE_STORE_FILE resolves to the debug keystore."
    }

    // Check c: RELEASE_STORE_FILE sits inside the repo working tree
    val repoRootCanonical = rootProject.rootDir.canonicalFile
    if (storeFileCanonical.path.startsWith(repoRootCanonical.path + File.separator) ||
        storeFileCanonical.path == repoRootCanonical.path
    ) {
        return@run "Release signing is not configured. RELEASE_STORE_FILE sits inside the repository working tree."
    }

    // Check b: The SHA-256 of the release keystore equals the SHA-256 of the debug keystore
    val debugKf = if (debugKeystoreFile1.exists()) debugKeystoreFile1 else if (debugKeystoreFile2.exists()) debugKeystoreFile2 else null
    if (debugKf != null && debugKf.exists()) {
        val releaseSha256 = getKeystoreSha256(storeFileObj, sPass, kAlias)
        val debugSha256 = getKeystoreSha256(debugKf, "android", "androiddebugkey")
        if (releaseSha256 != null && debugSha256 != null && releaseSha256.equals(debugSha256, ignoreCase = true)) {
            return@run "Release signing is not configured. The SHA-256 of the release keystore ($releaseSha256) equals the SHA-256 of the debug keystore ($debugSha256)."
        }
    }

    null
}

android {
    namespace = "com.aoclinic"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.aoclinic"
        minSdk = 26
        targetSdk = 35
        versionCode = 32
        versionName = "3.0.0"

        val googleWebClientId = localProperties.getProperty("GOOGLE_WEB_CLIENT_ID") ?: ""
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
        buildConfigField("boolean", "MEDIA_CLOUD_UPLOAD_ENABLED", "false")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        create("release") {
            val storeFileProp = keystoreProperties.getProperty("storeFile")
            val storePasswordProp = keystoreProperties.getProperty("storePassword")
            val keyAliasProp = keystoreProperties.getProperty("keyAlias")
            val keyPasswordProp = keystoreProperties.getProperty("keyPassword")

            if (!storeFileProp.isNullOrBlank() && !storePasswordProp.isNullOrBlank() &&
                !keyAliasProp.isNullOrBlank() && !keyPasswordProp.isNullOrBlank() &&
                file(storeFileProp).exists()
            ) {
                storeFile = file(storeFileProp)
                storePassword = storePasswordProp
                keyAlias = keyAliasProp
                keyPassword = keyPasswordProp
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (releaseGuardErrorMessage == null) signingConfigs.getByName("release") else null
            buildConfigField("String", "FIREBASE_EMULATOR_HOST", "\"\"")
            buildConfigField("String", "LEGACY_MEDIA_DIR", "\"AO_Clinic_Data\"")
        }
        debug {
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            resValue("string", "app_name", "AO Clinic DEV")
            buildConfigField("boolean", "APP_CHECK_DEBUG", "true")
            val emulatorHost = localProperties.getProperty("FIREBASE_EMULATOR_HOST") ?: ""
            buildConfigField("String", "FIREBASE_EMULATOR_HOST", "\"$emulatorHost\"")
            buildConfigField("String", "LEGACY_MEDIA_DIR", "\"AO_Clinic_Data_TEST\"")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }
    packaging {
        resources {
            excludes += "META-INF/INDEX.LIST"
            excludes += "META-INF/DEPENDENCIES"
        }
    }
    sourceSets {
        getByName("test") {
            assets.srcDir("$projectDir/schemas")
        }
        getByName("androidTest") {
            assets.srcDir("$projectDir/schemas")
        }
        // Expose database schemas to debug assets during test tasks so Room MigrationTestHelper can find them in Robolectric without bundling schemas in release APKs
        if (gradle.startParameter.taskNames.any { it.contains("test", ignoreCase = true) }) {
            getByName("debug").assets.srcDir("$projectDir/schemas")
        }
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.testLogging {
                    events("failed")
                    exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
                    showCauses = true
                    showStackTraces = true
                }
            }
        }
    }
}

tasks.withType<Test> {
    jvmArgs("-Djdk.attach.allowAttachSelf=true")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "false")
}

dependencies {
    // Firebase
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.appcheck.playintegrity)
    implementation(libs.firebase.appcheck.debug)
    implementation(libs.firebase.config)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.storage)
    implementation(libs.play.services.auth)

    // Force gRPC versions to fix Firestore crash
    implementation(libs.grpc.okhttp)
    implementation(libs.grpc.protobuf.lite)
    implementation(libs.grpc.stub)
    implementation(libs.grpc.android)

    // Credential Manager
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)

    // Core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    
    // Navigation
    implementation(libs.androidx.navigation.compose)

    // Icons & Fonts
    implementation(libs.font.awesome)
    implementation(libs.tabler.icons)
    implementation(libs.androidx.ui.text.google.fonts)

    // Room
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // DataStore & Serialization
    implementation(libs.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)

    // Media
    implementation(libs.exifinterface)
    implementation(libs.coil.compose)

    // Security
    implementation(libs.biometric)
    implementation(libs.sqlcipher)
    implementation(libs.sqlite.ktx)

    // Utils
    implementation(libs.work.runtime.ktx)
    implementation(libs.material)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.android.compiler)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.hilt.work)
    ksp(libs.hilt.compiler)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    // Testing
    testImplementation("org.json:json:20231013")
    testImplementation("org.jetbrains.kotlin:kotlin-reflect")
    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.room.testing)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.robolectric)
    testImplementation("androidx.compose.ui:ui-test-junit4")

    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.room.testing)
}

fun getKeystoreSha256(ksFile: File, pass: String, alias: String): String? {
    return try {
        val ks = KeyStore.getInstance("JKS")
        ksFile.inputStream().use { stream -> ks.load(stream, pass.toCharArray()) }
        val cert = ks.getCertificate(alias) ?: return null
        val digest = MessageDigest.getInstance("SHA-256")
        digest.digest(cert.encoded).joinToString(":") { b -> "%02X".format(b) }
    } catch (_: Exception) {
        null
    }
}



val releaseApkOutputDir = file("$projectDir/build/outputs/apk/release")

tasks.matching {
    it.name == "assembleRelease" || it.name == "bundleRelease" ||
    it.name == "packageRelease" || it.name == "validateSigningRelease"
}.configureEach {
    val errMessage = releaseGuardErrorMessage
    val outputDir = releaseApkOutputDir
    doFirst {
        if (errMessage != null) {
            if (outputDir.exists()) {
                outputDir.deleteRecursively()
            }
            throw GradleException(errMessage)
        }
    }
}
