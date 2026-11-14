import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    testImplementation(libs.junit)
}

tasks.test {
    useJUnit()
    testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

tasks.register<JavaExec>("exportWav") {
    group = "verification"
    description = "Write audition WAVs for every track/SFX (-Pdir=<output dir>, default build/haymaker-audio)."
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.agorevski.haymaker.audio.AuditionExport")
    workingDir = projectDir
    if (project.hasProperty("dir")) args(project.property("dir") as String)
}
