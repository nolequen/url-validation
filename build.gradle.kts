import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.dokka.javadoc)
    alias(libs.plugins.jmh)
    alias(libs.plugins.kover)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.maven.publish)
    id("dev.upwake.url.data")
}

kotlin {
    explicitApi()
    coreLibrariesVersion =
        libs.versions.kotlin.stdlib
            .get()
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
        apiVersion = KotlinVersion.KOTLIN_2_3
        languageVersion = KotlinVersion.KOTLIN_2_3
        freeCompilerArgs.addAll("-Xjdk-release=17", "-Xreturn-value-checker=full")
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 17
    options.encoding = "UTF-8"
}

dependencies {
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.assertj)
    testImplementation(libs.commons.validator)
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)

    jmh(libs.commons.validator)
}

tasks.test {
    useJUnitPlatform()
}

tasks.check {
    dependsOn(gradle.includedBuild("build-logic").task(":check"))
}

tasks.processResources {
    from("data/classification") {
        into("dev/upwake/url/data/classification")
    }
}

tasks.jar {
    manifest {
        attributes("Automatic-Module-Name" to "dev.upwake.url")
    }
    from(files("LICENSE", "NOTICE", "THIRD-PARTY-NOTICES")) {
        into("META-INF")
    }
}

mavenPublishing {
    publishToMavenCentral()
    signAllPublications()
    coordinates(group.toString(), "url-validation", version.toString())
    pom {
        name = "url-validation"
        description = "URL validation for the JVM: RFC 3986/3987 parsing, UTS #46 IDNA, IANA data, SSRF-safe host checks."
        url = "https://github.com/nolequen/url-validation"
        licenses {
            license {
                name = "The Apache License, Version 2.0"
                url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
                distribution = "repo"
            }
        }
        developers {
            developer {
                id = "nolequen"
                name = "nolequen"
                url = "https://github.com/nolequen"
            }
        }
        scm {
            url = "https://github.com/nolequen/url-validation"
            connection = "scm:git:https://github.com/nolequen/url-validation.git"
            developerConnection = "scm:git:ssh://git@github.com/nolequen/url-validation.git"
        }
    }
}
