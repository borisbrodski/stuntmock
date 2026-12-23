# Changelog

All notable changes to Stunt are documented here. The format follows [Keep a Changelog](https://keepachangelog.com/);
versions follow [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added

- Java 11 is the new baseline (was 17), and JUnit 5 and JUnit 6 are both supported: the library is compiled
  for Java 11 against the JUnit 5 API. The suite runs on Java 11 (JUnit 5.14), 17, 21 and 25 (JUnit 6.1) in CI,
  on Linux and Windows, plus an early look at the newest JDK that does not fail the build.
- Records, enums and sealed types in the classes under test are covered by tests; an instance mock of a
  sealed interface is refused with the classes that may be declared instead.
- Class files of every version since Java 2 can be declared, for the old jars of a legacy code base.
- Parallel execution: test classes may run in parallel to each other; a test that JUnit runs on another thread
  than its class (parallel methods) is failed with the reason instead of running without the class's
  declarations.
- `./gradlew test jacocoTestReport -Pcoverage` writes a coverage report.
- Website: a "Compatibility" section; its npm dependencies are updated (Astro 7.5) and free of known
  vulnerabilities.

### Changed

- Group and packages are `org.openbrod.stuntmock` (artifact `org.openbrod.stuntmock:stunt`), for the project home
  [stuntmock.openbrod.org](https://stuntmock.openbrod.org).

- Build: Gradle 9.9.4, ByteBuddy 1.18.17, Objenesis 3.6, JUnit 5.14.5 and 6.1.3 for the test suite,
  maven-publish plugin 0.37.0 (Central Portal only); the GitHub Actions of the workflows on their current majors.

### Fixed

- Calls with large arguments exhausted the heap: every traced call kept a full rendering of its arguments. A
  value is now rendered in at most 200 characters, an array or collection with its first 10 elements and its
  size; a `toString()` that throws or recurses is replaced by the object's identity.
- Declaring a core JDK class broke the test JVM (`ArrayList`) or was silently accepted (`String`, `Object`,
  `Thread`); primitives and arrays got a misleading message. Such declarations are now rejected with the reason,
  see "Limitations" in the reference.
- Instance mocks (`stubProxy`, `@Stub(proxy = true)`) of an interface or abstract class that is not public
  failed with ByteBuddy's "Invisible interface type". The proxy class is now defined in the package of its
  type, once per type instead of once per declaration.
- Classes in `javax` packages that come from libraries (JPA, CDI, servlet API) were treated as JDK classes:
  inherited methods were not intercepted and type resolvers were not asked. A JDK class is now recognized by
  its class loader.
- A method inherited from a superclass lost against an interface's default method of the same signature when
  Stunt resolved a method, so `mtd.declaredIn(Base.class)` missed it.
- A captor could not stand for a primitive parameter (`NullPointerException` in the closure):
  `arg.captor(int.class)` and `arg.captor(Integer.class)` now return zero from `capture()`, and so does
  `arg.any(int.class)`. A matcher that returns `null` on a primitive parameter is explained in the message.
- The second line of a call site in messages was a frame of the build tool (Gradle, Maven, IDE) instead of
  nothing, because the stack walk never saw the reflective frame it stops at.
- Keywords in messages depended on the default locale (`verıfy(...)` under a Turkish locale).
- A test instance that another extension failed to prepare left its field declarations behind for the first
  test of the next class.
- An initialization block that threw ran again for every test class, registering twice what it had registered
  before failing. It now runs once, and every class fails with its cause.
- Mapping a native method (`System.currentTimeMillis()`) blamed the declaration; the message now names the
  reason.
- `Invocation.callOriginal()` in a `thenDo` on an instance mock recursed until the stack overflowed; it now
  says that an instance mock has no original code.
- On JDK 24+ the test run printed a "terminally deprecated method in sun.misc.Unsafe" warning, caused by
  ByteBuddy's `AgentBuilder`. Stunt now registers a class file transformer of its own that looks at declared
  classes only, which also takes the agent out of the loading of every other class.

- `publishToMavenLocal` failed on Gradle 9 because the java plugin and the maven-publish plugin each built a
  javadoc jar into the same file; only the maven-publish plugin's jars remain.

- The javadoc task no longer needs network access: the Java API package index is checked in and linked
  offline, so the build works behind a corporate firewall.

- `FrozenClock` left a stale "frozen class" behind when a `static` nested test class ran before its enclosing
  class (Gradle's order); the enclosing class then started with an unfrozen clock. The frozen clock is now tied
  to the Stunt class scope instead of the lexical nesting of test classes.

## [0.1.0] – 2026-10-07

First public release.

- Declarations: `@Stub`, `@StubPartially`, `@Verify`, `@Audit`, on classes, methods, fields and parameters, and
  the four verbs on classes and single objects; explicit instance mocks with `@Stub(proxy = true)` / `stubProxy`.
- Mapping: `when` / `verify` with closures, bound and unbound method references, the class-and-closure form,
  private methods by name, and method groups (`mtd.getters()`, `mtd.named("set*")`, …).
- Chains: `thenReturn`, `thenReturns`, `thenThrow`, `thenDo`, `thenDoNothing`, `thenCallOriginal`; counts
  `times`, `minTimes`, `maxTimes`, `anyTimes`, `never`, per step; a specific chain beats a group, newest wins.
- Argument matchers in the `arg` namespace, with `any()` and `eq()` also unprefixed.
- Project setup: `StuntSettings` (type resolvers, call-site filtering, conventions, `initialization`, `defaults`),
  `StuntInitializer` via `META-INF/services`.
- Diagnostics: `Stunt.dump()`, failure messages with declaration and call sites rendered as stack-trace lines,
  infrastructure collapsing, `System.Logger` trace.
- `FrozenClock` for `java.time`, with `@PretendRunningAt` and `@RealClock`; off by default, enabled for every
  class with `StuntSettings.freezeClock(true)` or per class with `@ExtendWith(FrozenClock.class)`.
- JUnit 5 integration: both instance lifecycles, `@Nested` classes, leak-proof scopes.
