Test for Remote TestNG
====

## Background

Since TestNG Eclipse [6.9.11](https://github.com/cbeust/testng-eclipse/blob/master/CHANGES.md#6911), 
the plugin does not append any testng.jar to the runtime testng process. Instead, the testng-remote jar is appended,
which is used for communicating between the runtime testng process and the plugin.

When start the testng process, the testng-remote checks the version of runtime testng 
and load the corresponding adapter (aka. version specific) to perform the real testing.

As we can see there are lots of releases in the past, it's sort of hard to let testng-remote support all the versions, 
that's why only testng version >= 6.5.1 are supported.

However, we still want to have a view of how will testng-remote behave against the older versions.

## Usage

```bash
cd testng-remote/remote-test
mvn -e -DskipIntTest=false test
```

Each version runs a suite with one test that passes, one that fails and one that is skipped. The version passes only if
the client receives the expected events. The exit code is not enough: it is also 0 when TestNG runs no test.

TestNG 5.14.1 to 5.14.10 are experimental: they work with the adapter for TestNG 6.0, but we do not recommend them.
5.14.3 and 5.14.5 cannot run any test, because classes are missing from their jars. 5.14.8 is not on Maven Central.

To test only some versions:

```bash
mvn -e -DskipIntTest=false -Dtestng.versions=6.0,7.13.0 test
```

## Trouble shooting

* General error during conversion: Error grabbing Grapes -- \[download failed: org.testng\#testng;6.8.3!testng.jar\]
  if we get the above error, we need to clean up the cache of grape and maven:
  ```
  rm -r ~/.groovy/grapes/org.testng/testng
  rm -r ~/.m2/repository/org/testng/testng
  ```
