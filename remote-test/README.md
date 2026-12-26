Test for Remote TestNG
====

## Background

Since TestNG Eclipse [6.9.11](https://github.com/cbeust/testng-eclipse/blob/master/CHANGES.md#6911), 
the plugin does not append any testng.jar to the runtime testng process. Instead, the testng-remote jar is appended,
which is used for communicating between the runtime testng process and the plugin.

When start the testng process, the testng-remote checks the version of runtime testng 
and load the corresponding adapter (aka. version specific) to perform the real testing.

There are lots of releases in the past, so testng-remote does not support all of them. These tests check how it behaves
with each release on Maven Central, and with four older ones.

## TestNG versions

This table gives the results of the smoke test below, with the JSON protocol, and for three versions also
with the object and string protocols. It is not a promise of support for each
JDK, IDE or protocol. CI runs all the versions of Maven Central on JDK 11, and the oldest ones on JDK 21. The
integration with Eclipse is not verified.

| TestNG | Status |
| --- | --- |
| 6.0 and later | Compatible: they pass the smoke test. |
| 5.14.1 to 5.14.10 | Experimental: these tests check them with the adapter for TestNG 6.0, but we do not recommend them. |
| 4.4.7 to 5.14.0 | Experimental, with the adapter `remote4_4`. It accepts suite files only, not `-testclass` or `-methods`, and no `-groups` or `-excludegroups`. |
| 2.4 and 4.0 | Experimental, with the same adapter and the same limits. They are not on Maven Central. |
| 2.0 and 2.1 | Experimental, with the adapter `remote2_0`. It accepts suite files only, and no `-groups`. They are not on Maven Central. |
| Other versions before 4.4.7 | Not tested: we do not have their jars. The adapters accept 2.0 and later, so they may work. |

Some releases are exceptions:

- 5.0, 5.0.1, 5.14.3 and 5.14.5 cannot run any test, because classes are missing from their jars.
- 5.14.8 is not on Maven Central, so it is not tested.
- With 2.4 to 5.14.0, `-groups` and `-excludegroups` are errors and no test runs: with a suite file, these versions
  would ignore them and run the excluded tests.
- 5.14.1 to 5.14.9 ignore both options without any error: they use the adapter for TestNG 6.0.
- `-configfailurepolicy` works since 5.13. Before, it is an error and no test runs, because TestNG does not have it.
- The tests also skip a few 6.x and 7.x releases: see `versionBlackList` in `Tester.groovy`.

The messages of the oldest releases have less content, because their API does not give it:

- Before 5.13, the message for the start of a suite has no excluded methods, because the suite does not know them yet.
  Only the message for its end has them. So a client that reads them at the start, such as the Eclipse plug-in, gets none.
- Before 5.5, the number of the current invocation of a method is always 0.
- 4.4.7 and older give no excluded methods at all, and no parameters for a test with a data provider. At the end of a
  suite, they count each method once, even if it ran several times.
- 2.0, 2.1 and 2.4 do not tell when a method starts, so there is no start message.
- 2.0 and 2.1 run a test even if a configuration method failed before it. 2.1 does not report this failure.
- In 2.0, nobody can add a listener before the suite runs. So for 2.0 and 2.1, the adapter itself runs the tests of the
  suite one after the other, and sends the messages for the start and the end of the suite.

Some releases need more than their jar:

- 5.12.1 to 5.14.4 need `--add-opens java.base/java.lang=ALL-UNNAMED` on Java 16 and later. Without this JVM option,
  Guice 2 fails with an `InaccessibleObjectException`. The tests add it only for these versions.
- 5.12.1 to 5.14.2 and 6.8.15 need Guice 2.0 on the classpath (5.14.4 contains a copy of it), and 5.12.1 to 6.3 need BeanShell.
- Before 5.5, a suite file needs a DOCTYPE with the `http` address of the DTD: see `testng-remote-doctype.xml`. For 2.0
  to 2.4, the address is `http://beust.com/testng/testng-1.0.dtd`.

## Usage

```bash
cd testng-remote/remote-test
mvn -e -DskipIntTest=false test
```

Each version runs a suite with one test that passes, one that fails and one that is skipped. The version passes only if
the client receives the expected events. The exit code is not enough: it is also 0 when TestNG runs no test.

TestNG 2.0, 2.1, 4.0, 4.4.7, 5.1, 5.5, 5.12.1 and 5.14 also run a second suite, such as `detailed.xml`.
`DetailedMessages.groovy` checks the content of all their messages: counters, parameters, repeated invocations, configuration methods and excluded methods.

TestNG 2.0, 4.0 and 7.13.0 also run the first suite with the object and string protocols. `IdeSource.groovy` receives
the messages with the classes of testng-remote, as an IDE does.

`EventReceiverTest.groovy` and `ArchivedVersionsTest.groovy` run first. They check that malformed messages make a version
fail, and only this one, and that a download with a wrong checksum leaves no file.

To test only some versions:

```bash
mvn -e -DskipIntTest=false -Dtestng.versions=6.0,7.13.0 test
```

TestNG 2.0, 2.1, 2.4 and 4.0 run only when `testng.versions` names them. `ArchivedVersions.groovy` downloads their
original zip files from the Internet Archive and checks their SHA-256. They go to `target/testng-archives`, or to the
directory of `-Dtestng.archives`. If you already have the zip files there, it downloads nothing.

## Trouble shooting

* General error during conversion: Error grabbing Grapes -- \[download failed: org.testng\#testng;6.8.3!testng.jar\]
  if we get the above error, we need to clean up the cache of grape and maven:
  ```
  rm -r ~/.groovy/grapes/org.testng/testng
  rm -r ~/.m2/repository/org/testng/testng
  ```
