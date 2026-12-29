enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("androidx[.].*")
                includeGroupByRegex("com[.]android([.].*)?")
                includeGroupByRegex("com[.]google[.].*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("androidx[.].*")
                includeGroupByRegex("com[.]android([.].*)?")
                includeGroupByRegex("com[.]google[.].*")
            }
        }
        mavenCentral()
    }
}

includeBuild("build-logic")

rootProject.name = "WaifuPics"
include(":modules:instances:app")
include(":modules:instances:benchmark")
include(":modules:instances:desktop")
include(":modules:instances:web")
include(":modules:instances:ios")
include(":modules:features:random:cloud")
include("modules:features:root")
include(":modules:features:cache-datasource")
include(":modules:features:gallery")
include(":modules:features:about")
include(":modules:features:navigation")
include(":modules:core:image-action:core")
include(":modules:core:cache")
include(":modules:core:paths")
include(":modules:core:core-ui")
include(":modules:core:communication")
include(":modules:core:theme")
include(":modules:core:cloud")
include(":modules:features:settings")
include(":modules:features:random:image")
include(":modules:features:random:report")
include(":modules:features:random:filter")
include(":modules:core:result")
