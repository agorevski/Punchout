pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Haymaker"

// Pure-Kotlin (JVM) modules: no Android dependencies, fast unit tests.
include(":motion")    // pose frames -> semantic combat events (deterministic recognition engine)
include(":game")      // fight engine, opponent AI, damage, career/arcade/training logic, profiles
include(":pixelart")  // procedural original pixel-art sprite generation (IntArray images)
include(":audio")     // chiptune synth, sequencer, music + SFX generation (PCM)

// Android application: camera, MediaPipe pose, rendering, UI, audio output, persistence.
include(":app")
