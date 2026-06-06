allprojects {
    repositories {
        google()
        mavenCentral()
    }

    // The IDE's bundled Kotlin analyzer (compiler 2.1.0) can only read stdlib
    // metadata up to version 2.2.0. The Flutter plugins pull kotlin-stdlib
    // 2.3.x transitively, whose metadata the analyzer cannot read, which is the
    // sole cause of the "incompatible version of Kotlin" false-positive errors.
    // Pinning the stdlib family to 2.2.20 keeps the editor happy without
    // changing any app behaviour. The real Gradle build is unaffected.
    configurations.all {
        resolutionStrategy.eachDependency {
            if (requested.group == "org.jetbrains.kotlin" &&
                requested.name.startsWith("kotlin-stdlib")
            ) {
                useVersion("2.2.20")
                because("Align kotlin-stdlib with the IDE Kotlin analyzer (reads metadata up to 2.2.0).")
            }
        }
    }
}

val newBuildDir: Directory =
    rootProject.layout.buildDirectory
        .dir("../../build")
        .get()
rootProject.layout.buildDirectory.value(newBuildDir)

subprojects {
    val newSubprojectBuildDir: Directory = newBuildDir.dir(project.name)
    project.layout.buildDirectory.value(newSubprojectBuildDir)
}
subprojects {
    project.evaluationDependsOn(":app")
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}
