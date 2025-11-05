plugins {
    kotlin("jvm") version "2.2.20"
}

group = "org.example"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

dependencies {
    // https://mvnrepository.com/artifact/org.jsoup/jsoup
    implementation("org.jsoup:jsoup:1.21.2")

    implementation("ch.qos.logback:logback-classic:1.5.6")
    implementation("org.slf4j:slf4j-api:2.0.12")
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")

// https://mvnrepository.com/artifact/org.junit.jupiter/junit-jupiter-api
//testImplementation("org.junit.jupiter:junit-jupiter-api:6.0.0")
//    // https://mvnrepository.com/artifact/org.junit.jupiter/junit-jupiter-engine
//testImplementation("org.junit.jupiter:junit-jupiter-engine:6.0.0")
    testImplementation(kotlin("test"))
    implementation(kotlin("test"))

}

tasks.test {
    useJUnitPlatform()
}


kotlin {
    jvmToolchain(21)
}