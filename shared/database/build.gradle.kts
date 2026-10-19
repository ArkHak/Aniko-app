import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSetTree

plugins {
    id("aniko.kmp.library")
    id("aniko.kmp.sqldelight")
    id("aniko.lint")
}

android {
    namespace = "com.aniko.database"
    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
}

kotlin {
    // Инструментальный вариант Android получает тот же commonTest, что и JVM-тесты (P18.T1):
    // `connectedDebugAndroidTest` гоняет схему на СИСТЕМНОМ SQLite устройства через
    // AndroidSqliteDriver — sqlite-jdbc в desktop/androidUnit-тестах свежий и не видит синтаксис,
    // которого нет на Android 8–10 (minSdk 26 = SQLite 3.18). Запуск — вручную на эмуляторе
    // API 26–29 при изменениях `.sq`-схемы, в CI не входит.
    androidTarget {
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        instrumentedTestVariant.sourceSetTree.set(KotlinSourceSetTree.test)
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":shared:model"))
            api(libs.sqldelight.runtime)
            implementation(libs.sqldelight.coroutines.extensions)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.koin.core)
        }

        commonTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
        }

        androidMain.dependencies {
            implementation(libs.sqldelight.android.driver)
        }

        iosMain.dependencies {
            implementation(libs.sqldelight.native.driver)
        }

        getByName("desktopMain").dependencies {
            implementation(libs.sqldelight.sqlite.driver)
        }

        getByName("desktopTest").dependencies {
            implementation(libs.sqldelight.sqlite.driver)
        }

        getByName("androidUnitTest").dependencies {
            implementation(libs.sqldelight.sqlite.driver)
        }

        getByName("androidInstrumentedTest").dependencies {
            implementation(libs.sqldelight.android.driver)
            implementation(libs.androidx.test.core)
            implementation(libs.androidx.test.runner)
        }
    }
}
