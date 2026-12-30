import java.util.Properties
import org.gradle.api.GradleException
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun configValue(key: String): String =
    System.getenv(key) ?: localProperties.getProperty(key) ?: ""

fun quoted(value: String): String =
    "\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\""

val releaseStorePath = configValue("ANDROID_KEYSTORE_PATH")
val releaseStorePassword = configValue("ANDROID_KEYSTORE_PASSWORD")
val releaseKeyAlias = configValue("ANDROID_KEY_ALIAS")
val releaseKeyPassword = configValue("ANDROID_KEY_PASSWORD")

val rustJniLibsDir = layout.buildDirectory.dir("generated/rustJniLibs")

val buildRustJniLibs = tasks.register<Exec>("buildRustJniLibs") {
    group = "build"
    description = "Compila el núcleo Rust para Android y genera las librerías JNI."
    workingDir = rootProject.projectDir
    commandLine(
        "bash",
        rootProject.file("scripts/build_rust_android.sh").absolutePath,
        rustJniLibsDir.get().asFile.absolutePath,
    )
    inputs.file(rootProject.file("scripts/build_rust_android.sh"))
    inputs.file(rootProject.file("rust/Cargo.toml"))
    inputs.file(rootProject.file("rust/Cargo.lock"))
    inputs.dir(rootProject.file("rust/src"))
    outputs.dir(rustJniLibsDir)
}

android {
    namespace = "com.dannx.walls"
    compileSdk = 37
    // Compose 1.13 (BOM 2026.12.00) exige la API 37.1 o posterior.
    compileSdkMinor = 1

    signingConfigs {
        if (releaseStorePath.isNotBlank() && file(releaseStorePath).exists()) {
            create("release") {
                storeFile = file(releaseStorePath)
                storePassword = releaseStorePassword
                storeType = "PKCS12"
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    defaultConfig {
        applicationId = "com.dannx.walls"
        minSdk = 29
        targetSdk = 36
        versionCode = configValue("VERSION_CODE").toIntOrNull() ?: run {
            if (configValue("VERSION_NAME").isNotBlank()) {
                throw GradleException("VERSION_CODE inválido o ausente: define VERSION_CODE (entero).")
            }
            2
        }
        // Fallback para builds locales y de `main`: apunta a la próxima
        // versión (ver RELEASING.md).
        versionName = configValue("VERSION_NAME").ifBlank { "2.0.3" }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "SUPABASE_URL", quoted(configValue("SUPABASE_URL")))
        buildConfigField(
            "String",
            "SUPABASE_ANON_KEY",
            quoted(configValue("SUPABASE_ANON_KEY")),
        )
    }

    val releaseSigning = signingConfigs.findByName("release")

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = releaseSigning
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        // Copia de release para Macrobenchmark: mismo R8 y mismos recursos,
        // firmada con la clave de depuración para instalarla en un emulador.
        // No se publica y `app/src/benchmark/AndroidManifest.xml` la marca
        // como profileable.
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
        // Release sin R8 ni shrink, firmada con la clave de depuración. Sirve
        // para generar el Baseline Profile con nombres legibles: las reglas que
        // salen de aquí las remapea AGP contra el mapping de cada build
        // release, y así no quedan atadas a un mapping exacto. Tampoco se
        // publica y su manifiesto propio la marca como profileable.
        create("nonMinifiedRelease") {
            initWith(getByName("release"))
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeCompiler {
        reportsDestination = layout.buildDirectory.dir("compose-reports")
    }

    // Screenshot tests con Roborazzi: corren como tests unitarios (Robolectric),
    // sin emulador. Los dorados se versionan en src/test/screenshots.
    roborazzi {
        outputDir.set(file("src/test/screenshots"))
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperties["robolectric.pixelCopyRenderMode"] = "hardware"
                // Las capturas son las pruebas más lentas: corren solo a mano
                // (workflow de capturas), nunca en push ni en tags.
                it.filter {
                    if (providers.gradleProperty("screenshots").isPresent) {
                        includeTestsMatching("com.dannx.walls.ui.screenshot.*")
                    } else {
                        excludeTestsMatching("com.dannx.walls.ui.screenshot.*")
                    }
                }
            }
        }
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    sourceSets {
        getByName("main") {
            jniLibs.srcDir(rustJniLibsDir.get().asFile)
        }
    }
}

// Las librerías Rust solo hacen falta cuando alguna variante empaqueta JNI.
// Antes `preBuild` las compilaba para todo, incluidos lint y tests unitarios
// JVM, que no usan las .so. `-Pdannx.skipRustJni=true` permite además armar el
// APK de tests de instrumentación sin compilar las cuatro ABIs.
// Se decide en configuración (y no con `onlyIf`) para no romper la caché de
// configuración con una lambda que capture el script.
if (providers.gradleProperty("dannx.skipRustJni").orNull?.toBoolean() != true) {
    tasks.matching { task ->
        task.name.startsWith("merge") && task.name.endsWith("JniLibFolders")
    }.configureEach {
        dependsOn(buildRustJniLibs)
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.savedstate)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material3.window.size)
    implementation(libs.compose.material.icons)
    implementation(libs.androidx.graphics.shapes)
    implementation(libs.material.color.utilities)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.okhttp)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    // Screenshot tests en JVM: Robolectric dibuja Compose con Native Graphics.
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)

    androidTestImplementation(libs.junit)
    // Sin kotlinx-coroutines-test acá: la prueba usa runBlocking de la versión
    // que ya resuelve la app; una versión más nueva solo desalineaba el APK de
    // test contra el de la app en el emulador.
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
