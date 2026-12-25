# AGENTS.md

TestNG Remote runs TestNG in a JVM launched by an IDE (mainly the Eclipse plug-in) and streams results back over a socket or stdout. The user's project supplies the TestNG jar, so one distribution must work across many TestNG versions.

## Commands

```bash
./mvnw package                 # build and run unit tests
./mvnw clean install           # same, and install to ~/.m2

# one adapter's tests (-am builds the core module it depends on)
./mvnw package -pl remote7_9 -am -Dtest=Remote7_9_Test -Dsurefire.failIfNoSpecifiedTests=false

# one method: match the concrete subclass, since `RemoteTest#testJson` runs 0 tests
./mvnw package -pl remote7_9 -am '-Dtest=Remote*#testJson' -Dsurefire.failIfNoSpecifiedTests=false

# integration tests: runs many TestNG releases from Maven Central through remote-test
./mvnw -DskipIntTest=false clean install
```

- CI uses JDK 11, the source and target level.
- Tests open localhost ports 1242-1244, so don't run two builds at once.

## Architecture

- `remote/` (`testng-remote`): the core. `RemoteTestNG.main` detects the TestNG version (or takes `-version`), picks a `RemoteTestNGFactory` through `ServiceLoader`, and runs it. `AbstractRemoteTestNG` extends `TestNG` and holds the run loop. `strprotocol/` holds the messages and senders (`-protocol object|string|json|stdout`).
- `remote6_0/` ... `remote7_9/`: one adapter per TestNG version range. Each has only a `RemoteTestNG<ver>` and a `RemoteTestNGFactory<ver>` (registered with `@AutoService`), compiled against its own `testng.version` in `provided` scope. The `<name>` in each module's POM states its range.
- `dist/`: shades core and all adapters into `testng-remote-dist-*-shaded.jar`, the artifact IDEs use.
- `remote-test/`: Groovy integration tests, off by default. See its README.

## Constraints

- The core compiles against TestNG 6.5.1 but runs against newer ones. Reach newer APIs by reflection (as `RemoteTestNG` does for `debug`, `host`, `port`) or put the code in an adapter.
- The Eclipse plug-in references the constants at the top of `RemoteTestNG`; changing them breaks it.
- Gson is relocated to `org.testng.shaded.com.google.gson`. `org.testng.shaded.osgi.framework` is vendored source for version ranges.
- When several factories accept a version, the highest `getOrder()` wins.
- Adapter tests subclass `test.remote.RemoteTest` from the core test-jar and read XML from `remote/target/test-classes`.

## Adding an adapter

1. Create `remote<ver>/` from the latest adapter, including its test.
2. Narrow the previous factory's `VersionRange` (a bare `"7.9"` means 7.9 and up) and give the new one a higher `getOrder()`.
3. Add the module to the root `pom.xml` (`modules` and `dependencyManagement`) and to `dist/pom.xml` (dependency and shade `include`).

## Release

See `RELEASE.md`. Pushes to `master` publish a snapshot.
