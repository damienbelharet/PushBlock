import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.ksp)
}

android {
  namespace = "com.pushblock.app"
  compileSdk {
    version = release(37) {
      minorApiLevel = 0
    }
  }
  defaultConfig {
    applicationId = "com.pushblock.app"
    minSdk = 31
    targetSdk = 37
    // Incrément manuel à chaque nouvelle version installée : versionCode +1 (entier), versionName selon le changement.
    versionCode = 1
    versionName = "1.0.0"
  }

  // Signature release : lue dans keystore.properties (racine du projet, hors git).
  // Absent => le build debug marche, le build release échoue avec un message clair (voir tâche de garde plus bas).
  val keystoreFile = rootProject.file("keystore.properties")
  val keystoreProps = Properties().apply {
    if (keystoreFile.exists()) keystoreFile.inputStream().use { load(it) }
  }
  signingConfigs {
    create("release") {
      if (keystoreFile.exists()) {
        storeFile = rootProject.file(keystoreProps.getProperty("storeFile", ""))
        storePassword = keystoreProps.getProperty("storePassword")
        keyAlias = keystoreProps.getProperty("keyAlias")
        keyPassword = keystoreProps.getProperty("keyPassword")
      }
    }
  }

  buildTypes {
    debug {
      // Coexiste avec la release : autre package (com.pushblock.app.debug), nom et icône « DEV » (src/debug/res).
      applicationIdSuffix = ".debug"
      versionNameSuffix = "-dev"
    }
    release {
      signingConfig = signingConfigs.getByName("release")
      // Première release sans R8 (risque avec ML Kit) ; voir « À faire plus tard » dans docs/PROJECT_STATE.md.
      isMinifyEnabled = false
      isShrinkResources = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    aidl = false
    buildConfig = true
    shaders = false
  }

  // Robolectric (tests JVM du journal d'XP, plus tard captures et sémantique) lit les ressources fusionnées.
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      // Roborazzi sans son plugin Gradle : les captures sont toujours écrites (app/build/outputs/roborazzi), jamais comparées.
      all {
        it.systemProperty("roborazzi.test.record", "true")
        // PC de 7 Go : un seul processus de test à la fois, 1 Go de tas (réglage mémoire, voir PROJECT_STATE.md).
        it.maxParallelForks = 1
        it.maxHeapSize = "1g"
        // Police Google Sans Flex partout (une fonte variable de 3,9 Mo par graisse chargée) : la mémoire NATIVE des Typeface n'est rendue qu'au passage
        // du ramasse-miettes ou à la mort du processus ; le processus de test montait à 2,5 Go et était tué (code 137, puis plantage du PC).
        // forkEvery = 40 : le processus de test redémarre toutes les 40 classes et rend toute sa mémoire native.
        it.forkEvery = 40
        // Ramasse-miettes série : pas de fils GC parallèles ni de régions G1, empreinte minimale sur 7 Go (un seul cœur utile de toute façon).
        it.jvmArgs("-XX:+UseSerialGC")
      }
    }
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.graphics.shapes)
  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)
  // Instrumented tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  // Local tests: jUnit, coroutines, Android runner
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)

  // Instrumented tests: jUnit rules and runners
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)

  // Navigation
  implementation(libs.androidx.navigation3.ui)
  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)

  // CameraX
  implementation(libs.androidx.camera.core)
  implementation(libs.androidx.camera.camera2)
  implementation(libs.androidx.camera.lifecycle)
  implementation(libs.androidx.camera.view)

  // ML Kit Pose Detection
  implementation(libs.mlkit.pose.detection)
  // ML Kit Face Detection : sert uniquement à compter les personnes dans le cadre (pose = 1 seule personne)
  implementation(libs.mlkit.face.detection)

  // DataStore
  implementation(libs.androidx.datastore.preferences)

  // WorkManager (vérification périodique de la protection)
  implementation(libs.androidx.work.runtime.ktx)

  // Lifecycle Service
  implementation(libs.androidx.lifecycle.service)

  // Room : journal d'XP seulement (docs/PLAN_parcours.md §1.5). Schéma exporté dans app/schemas.
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.room.ktx)
  ksp(libs.androidx.room.compiler)
  testImplementation(libs.robolectric)
  testImplementation(libs.androidx.test.core)
  testImplementation(libs.androidx.test.ext.junit)
  // Captures et sémantique Compose en JVM (docs/PLAN_parcours.md §3.7) : Robolectric SDK 35, rendu natif.
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.roborazzi)
  testImplementation(libs.roborazzi.compose)
}

ksp {
  arg("room.schemaLocation", "$projectDir/schemas")
}


// Garde : un build release sans keystore.properties échoue tout de suite avec un message clair.
// (Le build debug n'est pas concerné.) Valeur capturée localement : compatible cache de configuration.
run {
  val keystorePresent = rootProject.file("keystore.properties").exists()
  tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    doFirst {
      if (!keystorePresent) {
        throw GradleException(
          "keystore.properties introuvable à la racine du projet : impossible de signer la release. " +
            "Voir « Procédure de release » dans docs/PROJECT_STATE.md (le build debug reste possible)."
        )
      }
    }
  }
}
