// The parser module: plain Kotlin, no Android — so we can prove it correct
// with fast unit tests on the PC before any phone is involved.
plugins {
    kotlin("jvm")
}

dependencies {
    testImplementation(kotlin("test")) // assertEquals etc.
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "failed", "skipped") // print each test result to the console
    }
}
