pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven(url = "https://jitpack.io")
    }
}
include(":app", ":libstreaming")
include(
    ":external:rtmpclient:common",
    ":external:rtmpclient:encoder",
    ":external:rtmpclient:rtmp",
    ":external:rtmpclient:rtsp",
    ":external:rtmpclient:srt",
    ":external:rtmpclient:udp",
    ":external:rtmpclient:library"
)
rootProject.name = "CameraPreviewApp"
