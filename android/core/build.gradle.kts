// Everything that decides what the learner sees next, with no Android in it: course model, grading, memory
// scheduling, lesson flow, word forms. Tests run on the plain JVM in seconds: `gradle :core:test`.
plugins {
    id("org.jetbrains.kotlin.jvm")
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.xerial:sqlite-jdbc:3.47.1.0")
}

// CourseDataTest plays every lesson of the compiled course
tasks.test {
    val db = rootProject.layout.projectDirectory.file("app/build/generated/content/content.db").asFile
    dependsOn(":app:buildContent")
    inputs.file(db)
    systemProperty("content.db", db.absolutePath)
    testLogging { showStandardStreams = true; exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
