plugins {
    kotlin("jvm") version "2.0.21"
    id("org.springframework.boot") version "3.2.5"
    id("io.spring.dependency-management") version "1.1.4"
    kotlin("plugin.spring") version "2.0.21"
}

group = "org.example"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webflux")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-reactor")

    implementation("com.opencsv:opencsv:5.9")

    implementation("org.deeplearning4j:deeplearning4j-core:1.0.0-M2.1")

    implementation("org.nd4j:nd4j-native-platform:1.0.0-M2.1")

    implementation("com.fasterxml.jackson.module:jackson-module-kotlin:2.17.0")

    implementation("com.fasterxml.jackson.dataformat:jackson-dataformat-yaml:2.17.0")

    implementation("com.github.ben-manes.caffeine:caffeine:3.1.8")
}

tasks.test {
    useJUnitPlatform()
}
kotlin {
    jvmToolchain(17)
}