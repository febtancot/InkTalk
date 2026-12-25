plugins {
    id("com.android.application")
}

android {
    namespace = "com.inktalk.ime"
    compileSdk = 37
    ndkVersion = "28.0.13004108"

    defaultConfig {
        applicationId = "com.inktalk.ime"
        minSdk = 26
        targetSdk = 34
        versionCode = 16
        versionName = "0.5.9"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
        }
        externalNativeBuild {
            cmake {
                targets += listOf("inktalk_rime")
                arguments += listOf(
                    "-DANDROID_STL=c++_static",
                    "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON",
                )
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.31.6"
        }
    }

    packaging {
        jniLibs.useLegacyPackaging = false
    }
}

val prepareLibrimeSources = tasks.register<Exec>("prepareLibrimeSources") {
    description = "Fetch and verify the pinned permissive librime Android build sources."
    group = "build setup"
    workingDir(rootProject.projectDir)
    commandLine("bash", rootProject.file("scripts/prepare_librime_sources.sh").absolutePath)
}

tasks.configureEach {
    if (name.startsWith("configureCMake")) {
        dependsOn(prepareLibrimeSources)
    }
}

dependencies {
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.google.mlkit:digital-ink-recognition:19.0.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
