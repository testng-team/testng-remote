package org.testng.remote;

import org.testng.Assert;
import org.testng.CommandLineArgs;
import org.testng.TestNGException;
import org.testng.annotations.Test;

import java.util.Arrays;

public class TestNGArgsTest {

  @Test
  public void copiesTheOptionsAndTheSuiteFiles() {
    RemoteArgs remoteArgs = new RemoteArgs();

    CommandLineArgs args = CommandLineArgsFactory.create(TestNGArgs.parse(remoteArgs,
        "-serport", "12345", "-dontexit",
        "-verbose", "2", "-groups", "fast", "-methods", "a.B.c,a.B.d", "-parallel", "tests",
        "first.xml", "second.xml"));

    Assert.assertEquals(remoteArgs.serPort, Integer.valueOf(12345));
    Assert.assertTrue(remoteArgs.dontExit);
    Assert.assertEquals(args.verbose, Integer.valueOf(2));
    Assert.assertEquals(args.groups, "fast");
    Assert.assertEquals(args.commandLineMethods, Arrays.asList("a.B.c", "a.B.d"));
    Assert.assertEquals(args.parallelMode, "tests");
    Assert.assertEquals(args.suiteFiles, Arrays.asList("first.xml", "second.xml"));
  }

  @Test
  public void keepsTheDefaultsOfTestNG() {
    CommandLineArgs expected = new CommandLineArgs();

    CommandLineArgs args = CommandLineArgsFactory.create(TestNGArgs.parse(new RemoteArgs(), "suite.xml"));

    Assert.assertEquals(args.xmlPathInJar, expected.xmlPathInJar);
    Assert.assertEquals(args.useDefaultListeners, expected.useDefaultListeners);
    Assert.assertEquals(args.suiteThreadPoolSize, expected.suiteThreadPoolSize);
  }

  // These options are not in the CommandLineArgs of every TestNG version.
  @Test
  public void readsTheOptionsOfTheConnection() {
    TestNGArgs args = TestNGArgs.parse(new RemoteArgs(), "-host", "example", "-port", "7", "-debug");

    Assert.assertEquals(args.host, "example");
    Assert.assertEquals(args.port, Integer.valueOf(7));
    Assert.assertTrue(args.debug);
  }

  @Test(expectedExceptions = TestNGException.class,
      expectedExceptionsMessageRegExp = "(?s).*does not support the option -useGlobalThreadPool.*")
  public void refusesAnOptionThatThisVersionDoesNotHave() {
    CommandLineArgsFactory.create(TestNGArgs.parse(new RemoteArgs(), "-useGlobalThreadPool"));
  }

  @Test
  public void aFlagTakesNoValue() {
    CommandLineArgs args =
        CommandLineArgsFactory.create(TestNGArgs.parse(new RemoteArgs(), "-randomizesuites", "true"));

    Assert.assertTrue(args.randomizeSuites);
    // As with the parser of TestNG, the word after a flag is a suite file.
    Assert.assertEquals(args.suiteFiles, Arrays.asList("true"));
  }

  @Test
  public void useDefaultListenersTakesAValue() {
    CommandLineArgs args =
        CommandLineArgsFactory.create(TestNGArgs.parse(new RemoteArgs(), "-usedefaultlisteners", "false"));

    Assert.assertEquals(args.useDefaultListeners, "false");
  }
}
