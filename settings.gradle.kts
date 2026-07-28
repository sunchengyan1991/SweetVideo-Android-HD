pluginManagement {
    resolutionStrategy {
        eachPlugin {
            when (requested.id.id) {
                "com.android.application" ->
                    useModule("com.android.tools.build:gradle:${requested.version ?: "8.7.3"}")
                "org.jetbrains.kotlin.android" ->
                    useModule("org.jetbrains.kotlin:kotlin-gradle-plugin:${requested.version ?: "2.0.21"}")
                "org.jetbrains.kotlin.plugin.compose" ->
                    useModule("org.jetbrains.kotlin:compose-compiler-gradle-plugin:${requested.version ?: "2.0.21"}")
            }
        }
    }
    repositories {
        maven("https://repo.huaweicloud.com/repository/maven/")
        maven("https://repo.huaweicloud.com/repository/google/")
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven("https://repo.huaweicloud.com/repository/maven/")
        maven("https://repo.huaweicloud.com/repository/google/")
        google()
        mavenCentral()
    }
}

rootProject.name = "SweetVideoAndroid"
include(":app")
