plugins {
    `java-library`
    jacoco
    id("com.vanniktech.maven.publish") version "0.37.0"
}

group = "org.openbrod.stuntmock"
version = providers.gradleProperty("version").orElse("0.1.0-SNAPSHOT").get()
description = "Stunt - a mocking framework for JUnit 5 that changes classes in place"

// The library runs on Java 11 and newer. JDK 21 compiles it (--release 11); the suite runs on the JDK given with
// -PtestJdk, default 21:  ./gradlew test -PtestJdk=11          (and -PtestJunit=5 for JUnit 5 on Java 17+)
val minimumJava = 11
val testJdk = providers.gradleProperty("testJdk").map { it.toInt() }.orElse(21).get()
if (testJdk < minimumJava) {
    throw GradleException("-PtestJdk=$testJdk: Stunt runs on Java $minimumJava and newer")
}
// Tests of language features newer than the baseline (records, enums with bodies, sealed types) live in
// src/test/java17 and are compiled and run on Java 17+ only.
val java17Tests = testJdk >= 17

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
    // sources and javadoc jars come from the maven-publish plugin (a second pair here would write the same files)
}

sourceSets {
    test {
        java {
            if (java17Tests) {
                srcDir("src/test/java17")
            }
        }
    }
}

tasks.assemble {
    dependsOn(tasks.withType<org.gradle.jvm.tasks.Jar>()) // build/libs holds the sources and javadoc jars too, and `build` checks the javadoc
}

repositories {
    mavenCentral()
}

val byteBuddyVersion = "1.18.17"
val objenesisVersion = "3.6"
// Stunt is an extension for the JUnit Jupiter API of JUnit 5 and JUnit 6 alike. It is compiled against JUnit 5,
// whose class files Java 11 can read. The suite runs on JUnit 6 where the JDK allows it (Java 17+) and on JUnit 5
// below; -PtestJunit=5 runs it on JUnit 5 on any JDK.
val junit5Version = "5.14.5"
val junit6Version = "6.1.3"
val testJunit = providers.gradleProperty("testJunit").map { it.toInt() }.orElse(if (testJdk >= 17) 6 else 5).get()
if (testJunit != 5 && testJunit != 6 || testJunit == 6 && testJdk < 17) {
    throw GradleException("-PtestJunit=$testJunit with -PtestJdk=$testJdk: JUnit 5 runs on Java 11+, JUnit 6 on Java 17+")
}

dependencies {
    api("net.bytebuddy:byte-buddy:$byteBuddyVersion")
    api("net.bytebuddy:byte-buddy-agent:$byteBuddyVersion")
    implementation("org.objenesis:objenesis:$objenesisVersion")
    compileOnly("org.junit.jupiter:junit-jupiter-api:$junit5Version")

    if (testJunit == 6) {
        testImplementation(platform("org.junit:junit-bom:$junit6Version"))
    }
    else {
        testImplementation(platform("org.junit:junit-bom:$junit5Version"))
    }
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    // -classfile: ByteBuddy's classes carry @SuppressFBWarnings, whose annotation type is an optional dependency
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Xlint:-processing", "-Xlint:-classfile", "-parameters"))
}
tasks.compileJava {
    options.release.set(minimumJava)
}
tasks.compileTestJava {
    // the test classes must load on the JDK the suite runs on, and may read the class files of its JUnit
    options.release.set(if (java17Tests) 17 else minimumJava)
}

tasks.withType<Javadoc>().configureEach {
    (options as StandardJavadocDocletOptions).apply {
        addStringOption("Xdoclint:all,-missing", "-quiet")
        // JDK types link to the Java 11 API docs; the package index is checked in (gradle/javadoc/jdk11/element-list,
        // generated from the JDK's java.* modules) so that the build never needs network access
        linksOffline("https://docs.oracle.com/en/java/javase/11/docs/api/", layout.projectDirectory.dir("gradle/javadoc/jdk11").asFile.path)
    }
}

tasks.test {
    useJUnitPlatform()
    javaLauncher.set(javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(testJdk))
    })
    // fixture classes under ...unit.fixtures are run by tests through the launcher, not by the suite
    filter { excludeTestsMatching("org.openbrod.stuntmock.unit.fixtures.*") }
    // Stunt attaches its agent dynamically; this flag silences the JDK 21+ warning and keeps dynamic
    // attach working should a future JDK disable it by default (JEP 451).
    jvmArgs("-XX:+EnableDynamicAgentLoading")
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = false
    }
    // Guard against silently losing tests (a refactoring that drops a block): the suite must not shrink.
    // Raise the number when tests are added; lower it only in a commit that deliberately removes tests.
    // src/test/java17 holds 6 of them, which Java 11 does not run.
    val expectedMinTests = if (java17Tests) 374 else 368
    var executed = 0L
    addTestListener(object : TestListener {
        override fun beforeSuite(suite: TestDescriptor) = Unit
        override fun afterSuite(suite: TestDescriptor, result: TestResult) = Unit
        override fun beforeTest(testDescriptor: TestDescriptor) = Unit
        override fun afterTest(testDescriptor: TestDescriptor, result: TestResult) {
            executed++
        }
    })
    doLast {
        if (executed < expectedMinTests) {
            throw GradleException("Test suite shrank: $executed tests executed, expected at least $expectedMinTests")
        }
    }
}

// Coverage is opt-in, because the JaCoCo agent is a second class-file transformer next to Stunt's own:
// ./gradlew test jacocoTestReport -Pcoverage   ->  build/reports/jacoco/test/html/index.html
jacoco {
    toolVersion = "0.8.14"
}
tasks.test {
    extensions.configure<JacocoTaskExtension> {
        isEnabled = providers.gradleProperty("coverage").isPresent
    }
}
tasks.jacocoTestReport {
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}

tasks.jar {
    manifest {
        attributes(
            "Implementation-Title" to "Stunt",
            "Implementation-Version" to project.version,
            "Automatic-Module-Name" to "org.openbrod.stuntmock"
        )
    }
}

mavenPublishing {
    publishToMavenCentral(automaticRelease = true)
    signAllPublications()
    coordinates("org.openbrod.stuntmock", "stunt", version.toString())

    pom {
        name.set("Stunt")
        description.set("A mocking framework for JUnit 5 that changes classes in place: statics, privates, fresh instances, JDK classes.")
        url.set("https://stuntmock.openbrod.org")
        inceptionYear.set("2026")
        licenses {
            license {
                name.set("The Apache License, Version 2.0")
                url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                distribution.set("repo")
            }
        }
        developers {
            developer {
                id.set("borisbrodski")
                name.set("Boris Brodski")
                email.set("Boris@Brodski.name")
                url.set("https://github.com/borisbrodski")
                roles.set(listOf("architect"))
            }
        }
        scm {
            url.set("https://github.com/borisbrodski/stuntmock")
            connection.set("scm:git:https://github.com/borisbrodski/stuntmock.git")
            developerConnection.set("scm:git:ssh://git@github.com/borisbrodski/stuntmock.git")
        }
    }
}
