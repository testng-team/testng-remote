Remote TestNG
====

[![Build Status](http://img.shields.io/travis/testng-team/testng-remote.svg)](https://travis-ci.org/testng-team/testng-remote)
[![Coverage Status](https://coveralls.io/repos/github/testng-team/testng-remote/badge.svg)](https://coveralls.io/github/testng-team/testng-remote)

TestNG Remote - the modules for running TestNG remotely. This is normally used by IDE to communicate with TestNG runtime, e.g. receive the Test Result from runtime so that can display them on IDE views.

### Current Release Version

```xml
<dependency>
  <groupId>org.testng.testng-remote</groupId>
  <artifactId>testng-remote-dist</artifactId>
  <version>1.8.1</version>
  <classifier>shaded</classifier>
</dependency>
```

From 2.0, the `groupId` is `org.testng`. The names of the adapters get a second hyphen: `testng-remote7_9` is now
`testng-remote-7_9`. The other names do not change. Maven follows the old coordinates of the core, of
`testng-remote-dist` and of the adapters, with a warning. It does not for `testng-remote-parent` and
`testng-remote-test`, which are internal. Gradle does not follow them for the `shaded` jar, so change them in your build.
