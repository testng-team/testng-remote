# AGENTS.md

TestNG Remote runs TestNG in a JVM launched by an IDE (mainly the Eclipse plug-in) and streams results back over a socket or stdout. The user's project supplies the TestNG jar, so one distribution must work across many TestNG versions.

## Commands

```bash
./mvnw package                 # build and run unit tests
./mvnw clean install           # same, and install to ~/.m2

# one adapter's tests (-am also builds and tests the core)
./mvnw package -pl remote7_9 -am

# the 7.13 adapter against the TestNG 8 snapshot (needs Java 21)
./mvnw -Ptestng8 -pl remote7_13 -am verify

# one method: match the concrete subclass, since `RemoteTest#testJson` runs 0 tests
./mvnw package -pl remote7_9 -am '-Dtest=Remote*#testJson' -Dsurefire.failIfNoSpecifiedTests=false

# integration tests: runs many TestNG releases from Maven Central through remote-test
./mvnw -DskipIntTest=false clean install

# integration tests for some TestNG versions only
./mvnw -DskipIntTest=false -Dtestng.versions=6.0,7.13.0 clean install

# TestNG 2.0 to 4.0: downloads them from the Internet Archive (see remote-test/README.md)
./mvnw -DskipIntTest=false -Dtestng.versions=2.0,2.1,2.4,4.0 clean install
```

- The source and target level is 11. CI builds on JDK 11, plus three jobs on JDK 21: TestNG 8 (its snapshot and the integration tests of its releases), and the integration tests of TestNG 2.0 to 4.0 and of TestNG 4 and 5. The integration tests skip TestNG 8 before Java 21, so add each new release of it to `-Dtestng.versions` in the TestNG 8 job.
- A `-Dtest` pattern that matches nothing still passes, so check the adapter's `Tests run` count.
- Unit tests open localhost ports 1242-1244, so don't run two builds at once.
- Integration tests run the dist jar cached in `~/.groovy/grapes`, which may be older than your build; clear `org.testng/testng-remote-dist` there first. CI also copies `remote-test/src/test/resources/grapeConfig.xml` to `~/.groovy` and clears some `~/.m2` entries (see `ci.yml`). Ask before changing these home-directory files.

## Architecture

- `remote/` (`testng-remote`): the core. `RemoteTestNG.main` parses the command line with `TestNGArgs`, detects the TestNG version (or takes `-version`), picks a `RemoteTestNGFactory` through `ServiceLoader`, and runs it. `AbstractRemoteTestNG` extends `TestNG` and holds the run loop. `strprotocol/` holds the messages and senders (`-protocol object|string|json|stdout`).
- `remote2_0/` ... `remote7_13/`: one adapter per TestNG version range. Each has a `RemoteTestNG<ver>` and a `RemoteTestNGFactory<ver>` (registered with `@AutoService`), compiled against its own `testng.version` in `provided` scope. The `<name>` in each module's POM states its range. `remote4_4` does not extend `TestNG`, because its API changed too much: it extends `SuiteFileRemoteTestNG` of the core. So does `remote2_0`, which calls TestNG only by reflection, because these versions have the package `com.beust.testng` and are not on Maven Central. The other adapters before 7.9 wrap the `TestRunner` factory; `remote7_9` registers `RemoteTestListener7_9` and creates no `TestRunner`. `remote7_13` extends it, and configures TestNG with its public setters instead of `CommandLineArgs`.
- `dist/`: shades core and all adapters into `testng-remote-dist-*-shaded.jar`, the artifact IDEs use.
- `relocation/`: POMs without code, one for the core, for `testng-remote-dist` and for each adapter of 1.8.1. They send the builds that still use the coordinates before 2.0, such as `org.testng.testng-remote:testng-remote7_9`, to the new ones, `org.testng:testng-remote-7_9`. A new adapter needs none. `testng-remote-parent` and `testng-remote-test` have none on purpose: they are internal, and Maven does not look for a parent POM as it does for a dependency. `relocation/check.sh` tests all this with Maven, and CI runs it.
- `prototype/`: the study of [#266](https://github.com/testng-team/testng-remote/issues/266), in the Maven profile `prototype` only. Nothing publishes it, and no other module may depend on it. See its README.
- `remote-test/`: Groovy integration tests, off by default. `Tester.groovy` runs each version, and `DetailedMessages.groovy` checks the full content of the messages for a few old ones. `protocolVersions` in `Tester.groovy` lists the versions that also run with the object and string protocols. See its README.

## Constraints

- The core compiles against TestNG 6.5.1 but runs on every version from 6.0 up, older and newer. As an experiment, `remote2_0` runs 2.0 and 2.1, `remote4_4` runs 2.4 to 5.14, and `remote6_0` runs 5.14.1 to 5.14.10 (see `remote-test/README.md`). So a class that `remote4_4` uses must not name a type or a method that these versions lack, except inside a `catch` of the linkage error. TestNG 2.0 and 2.1 have no `org.testng` at all: a class of the core that `remote2_0` uses must link without it, so throw with `TestNGErrors.create`, and put no TestNG type in the signature of a method that Java serialization or JCommander reads. `MessagesWithoutTestNG` tests this. Don't call APIs that newer versions removed (such as `Maps.newHashMap`); reach version-specific ones by reflection or put the code in an adapter.
- `TestNGArgs` copies TestNG's option list, because `CommandLineArgs` lost its JCommander annotations in 7.13.0. Add each new TestNG option there, and in `RemoteTestNG7_13.configure`.
- TestNG 9.0 removes `CommandLineArgs`. In the core, only `CommandLineArgsFactory` and the body of `AbstractRemoteTestNG.configure` may name it: a field or a method signature with this type breaks reflection on the class. `RemoteTestNG7_13` must not use it: its tests compare it with `CliConfigurer`, which stays in `testng-cli`.
- The Eclipse plug-in references the constants at the top of `RemoteTestNG`; changing them breaks it.
- Gson and JCommander are shaded into the core and relocated under `org.testng.shaded`. `org.testng.shaded.osgi.framework` is vendored source for version ranges.
- Keep factory version ranges disjoint. `getOrder()` (highest wins) breaks ties, both through `ServiceLoader` and in the fallback jar scan.
- Adapter tests subclass `test.remote.RemoteTest` from the core test-jar and read XML from `remote/target/test-classes`.

## Adding an adapter

1. Create `remote<ver>/` from the latest adapter, including its test. Its artifact is `testng-remote-<ver>`, with a hyphen that the directory does not have.
2. Narrow the previous factory's `VersionRange` (a bare `"7.9"` means 7.9 and up) and give the new one a higher `getOrder()`. Update both POMs' `<name>` ranges and set the new `testng.version`. Start the new factory's `VersionRange` where the previous one now ends, and update any version its test passes. `remote7_13/pom.xml` also tests against TestNG 8; move that run if the new adapter takes over that version. The factory with the highest order gets the unreleased builds of unknown version, so `RemoteTestNGFactory7_13` refuses the builds without `setCommandLineMethods`, a method that TestNG 7.13 added, and they go to `remote7_9` (see its 7.4.0 and 7.5.1 runs). It checks this one method, not all those it calls. Do the same in a new adapter that needs new methods.
3. Add the module to the root `pom.xml` (`modules` and `dependencyManagement`) and to `dist/pom.xml` (dependency and shade `include`).

## Release

See `RELEASE.md`. Pushes to `master` publish a snapshot.
