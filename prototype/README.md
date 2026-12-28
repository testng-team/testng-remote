# Prototype: shared adapters without transport

This is the result of the study in [#266](https://github.com/testng-team/testng-remote/issues/266). It is an
experiment: it is in the Maven profile `prototype` only, so no release, no snapshot and no jar of testng-remote has it.

The question: testng-remote and the native TestNG runner of Gradle both adapt to many TestNG versions. Can they share
that code, without the protocol of testng-remote?

## Recommendation

**Extract the selected helpers, after 2.0, and use them in testng-remote first.** Do not extract a complete launcher,
and do not propose it to Gradle yet.

- It works. One listener bridge and six setters, in 276 lines without comments, run TestNG 6.0 to 8.0 in two consumers.
- testng-remote gains the most. One adapter of 89 lines can replace those for 6.5.1 to 7.12, which have 456, and it
  fixes two defects of theirs (see below).
- Gradle gains less: 158 lines, about 30 % of its TestNG code. That is less than the size of the library, so for Gradle
  alone it does not pay.
- Gradle may drop its native TestNG runner: [gradle/gradle#35975](https://github.com/gradle/gradle/issues/35975) asks
  whether to deprecate it before Gradle 10. We need its decision, and the measurements of
  [testng#4060](https://github.com/testng-team/testng/issues/4060), before we propose anything there.

## What is here

- `compat/`: the prototype, package `org.testng.compat`, for Java 8. Its tests have the second consumer,
  `NativeRunner`, which has the same needs as the runner of Gradle.
- `remote-consumer/`: an adapter for the existing launcher of testng-remote. Its test runs the launcher with the current
  adapters and with this one, and compares all the messages that the client receives.

```bash
./mvnw -DskipTests install
./mvnw -Pprototype -pl prototype/compat,prototype/remote-consumer verify

# with TestNG 8 too, on Java 21
./mvnw -Pprototype,testng8 -pl prototype/compat,prototype/remote-consumer verify

# the second consumer on Java 8
./mvnw -Pprototype -pl prototype/compat verify -Djvm=/path/to/jdk8/bin/java
```

## The boundary

The consumer creates the `TestNG` object, calls the stable methods itself, and calls `run()`:

```java
JvmListenerOrder.callBridgedListenersLast(); // optional, only for a launcher that owns the JVM

TestNG testNG = new TestNG(false);
testNG.setTestClasses(classes);

TestNGSetup setup = TestNGSetup.of(testNG);
setup.setConfigFailurePolicy("continue").setParallel("methods");
setup.addListener(myListener); // can also implement ConfigurationEvents and ClassEvents

testNG.run();
```

So the prototype opens no socket, prints nothing, never calls `System.exit`, and hides no exception. A setting that the
TestNG version lacks throws `UnsupportedFeatureException`, and the consumer decides if that is an error. The filters,
reports, retries, forks and user listeners stay with the consumer.

It never reads the TestNG version. It looks for the method or the interface that it needs, so it also works with
unreleased builds.

## Inventory

| Concern | testng-remote | Gradle 9.9.4 | Prototype |
| --- | --- | --- | --- |
| Version detection | `RemoteTestNG`, about 280 lines, to choose an adapter | None: it looks for the methods | Not needed |
| Choice of the adapter | `ServiceLoader`, version ranges, order | None | Not needed |
| Options | `TestNGArgs`, then `CommandLineArgs` or the setters (7.13) | `TestNGSpec`, then the setters | Only the setters that changed |
| `setConfigFailurePolicy`, `setParallel` | In `CommandLineArgs` | Reflection for the first one. The second one uses the `String` form, which TestNG 9 removes | Both forms |
| `setGroupByInstances`, `setPreserveOrder`, `setSuiteThreadPoolSize` | In `CommandLineArgs` | Reflection | Yes |
| Thread pool factory | In the 7.13 adapter | Reflection, two forms | Both forms |
| Result listener | A custom `TestRunner` factory before 7.9, which uses internal types. `addListener` since 7.9 | A proxy, with `addListener(Object)`, which TestNG 9 removes | A proxy, with `addListener(ITestNGListener)` where it exists |
| Configuration listener | `IResultListener2`, internal | Its own interface, and a proxy | `ConfigurationEvents` |
| Class listener | None | Its own interface, and a proxy | `ClassEvents` |
| Order after the listeners of the user | Since 7.9, with a system property | None | Since 7.8, with the same property |
| Start of the suites, exit code, errors | `AbstractRemoteTestNG` | The worker | Not here, on purpose |
| TestNG before 6.0 | `remote2_0`, `remote4_4`, `remote6_0` | 5.x by the same proxy | Not a goal |

TestNG itself has code for the proxy of Gradle: `TestListenerHelper` ignores the exceptions of `org.gradle.internal`,
because that proxy does not know the listener methods with two parameters. The proxy of the prototype ignores unknown
methods, so it does not need this.

## Results

Measured on 2026-12-27.

### With the launcher of testng-remote

With a suite of two tests that has failures, skipped tests, a data provider, configuration failures and a listener of the
user, the client received exactly the same JSON messages with 19 of the 22 versions tried from 6.5.1 to 8.0. The three
others show defects of the current adapters:

- **6.9.13.6 and 7.0.0: some messages come twice** when the suite has several `<test>`. 7.1.0 has the same defect. The
  adapter adds a new listener for each `<test>`, and these versions share the listeners between them. The prototype adds
  one listener, so it sends each message once.
- **7.8.0: a result that a listener of the user changed is sent with its old status.** The property for the order
  already works in 7.8, but only the adapter for 7.9 uses it.

### With an isolated consumer

`NativeRunner` runs on 6.0 to 8.0. TestNG and the tests are in one class loader, and the prototype and the
consumer in a child of it that TestNG cannot see, as in a Gradle worker. The results are the same on Java 8, 11 and 21,
for the versions that run there.

### With Gradle

As a one-time check, outside this repository, we changed the TestNG runner of a local copy of Gradle 9.9.4 to use the
prototype. The JUnit XML reports were the same as with the original for 6.0, 6.3.1, 6.8.8, 6.9.10, 6.9.13.6, 6.14.3,
7.0.0, 7.5.1, 7.8.0, 7.13.0 and 8.0, with the 6.x versions on Java 8 workers.

With `callBridgedListenersLast()` too, there is one difference, since 7.8: when a listener of the user makes a failed
test pass, Gradle reports a pass, as TestNG does. The original reports a failure.

| Lines without comments and imports | Before | After | Removed |
| --- | --- | --- | --- |
| testng-remote, adapters for 6.5.1 to 7.12 | 456 | 89 | 367 |
| Gradle, TestNG runner and its listeners | 520 | 362 | 158 |
| The prototype itself | 0 | 276 | -276 |

### Java 8, modules and packaging

- **Java 8:** the prototype is Java 8 bytecode. testng-remote needs Java 11, so its core cannot be the shared part:
  Gradle still starts workers on Java 8.
- **Class loaders:** the prototype must be in a class loader that sees TestNG, next to the consumer or below TestNG. It
  finds TestNG from its own class loader, never from the context one.
- **Modules:** it works on the module path with a named consumer, with TestNG 7.13 and 8.0, with the automatic
  module name `org.testng.compat`. The test packages must be open to `org.testng`, as usual.
- **Service loading:** none, so nothing to merge when a tool shades it.
- **Dependencies:** none. TestNG is `provided`, so it never brings a version of TestNG to a project.
- **Shading:** a consumer can relocate it. `callBridgedListenersLast()` takes the name of the package at run time.

## Remaining gaps

- The prototype does not hide the changes of TestNG in the events. From 6.3 to 6.8, the suite events come twice. The start
  event of a skipped test, and the status of a skipped configuration method, depend on the version. A consumer must
  still handle them, as Gradle does.
- Before 6.5.1, a result does not give its `<test>`, so testng-remote needs `remote6_0` for these versions.
- TestNG 6.0 sends the configuration events only to a listener that is an `ITestListener` too.
- TestNG keeps only one listener of each class (seen from 6.10 to 8.0), and two proxies with the same interfaces have
  the same class. So the prototype uses a proxy only for a listener with `ConfigurationEvents` or `ClassEvents`, and it
  refuses a second one with the same interfaces.
- `callBridgedListenersLast()` works only for the listeners with a proxy. It does nothing before 7.8.
- It also sets a system property, which TestNG reads once. So it acts on every `TestNG` object in the JVM, and nothing
  can restore the order after the first run. Another runner in the same JVM gets the new order too if it uses this
  library without relocating it. That is why it is in its own class, `JvmListenerOrder`, for the launcher that owns the
  JVM. It keeps the packages that the property already has.
- The adapter for 7.13 is still useful: it configures TestNG without `CommandLineArgs`, which TestNG 9 removes.
- TestNG 9 is not tested, because it does not exist yet.
- The integration with Eclipse is not tested. Only the JSON protocol is.

## If we proceed

1. After 2.0, move `compat/` to a normal module, shade it in `testng-remote-dist`, and replace the adapters for 6.5.1 to
   7.12. This does not change the protocol.
2. Keep the package out of the public API of testng-remote until a second real consumer uses it.
3. Wait for Gradle's decision on #35975 and for our measurements before any proposal.
4. New needs of runners belong in the API of TestNG itself
   ([testng#3409](https://github.com/testng-team/testng/issues/3409)). This library only covers the versions that already
   exist.
