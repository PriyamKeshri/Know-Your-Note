plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Deliberately a plain JVM module, not an Android one. Everything the adjudication depends on —
// the RBI table, the rules, and the whole measurement pipeline — is free of Android APIs, and
// keeping it in its own module enforces that at build time rather than by convention. It also
// lets the tests use ImageIO to read fixture photographs, which an Android unit test cannot.
//
// This was briefly a Kotlin Multiplatform module with iOS targets alongside this one, while an
// iOS build was in progress. That work was dropped, and carrying the multiplatform plugin for a
// single JVM target would only have left a confusing artifact of it behind, so this module is
// back to what it was before: plain Kotlin on the JVM.
kotlin {
    jvmToolchain(17)
}

dependencies {
    testImplementation(kotlin("test"))
    testImplementation(libs.junit)

}
