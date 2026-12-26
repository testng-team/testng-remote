package org.testng.remote.support;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.testng.remote.TestNGArgs;

import test.remote.sample.AlwaysFails;

public class SkipFailedInvocationCountsTest {

  /** Only the attribute of the test: TestNG 5 itself ignores the one of the suite. */
  @DataProvider
  public Object[][] attributes() {
    return new Object[][] {
      {"", 3},
      {" skipfailedinvocationcounts=\"true\"", 1},
    };
  }

  @Test(dataProvider = "attributes")
  public void appliesTheAttribute(String attribute, int expected) throws IOException {
    AlwaysFails.invocations = 0;
    Path directory = Files.createTempDirectory("skip");
    Path suite = directory.resolve("suite.xml");
    Files.write(suite, ("<!DOCTYPE suite SYSTEM \"http://testng.org/testng-1.0.dtd\">"
        + "<suite name=\"s\"><test name=\"t\"" + attribute + "><classes><class name=\""
        + AlwaysFails.class.getName() + "\"/></classes></test></suite>").getBytes());

    RemoteTestNG4_4 remote = new RemoteTestNG4_4();
    remote.dontExit(true);
    remote.setProtocol("stdout");
    remote.setSerPort(1);
    remote.configure(TestNGArgs.parse(new String[] {
        "-d", directory.toString(), "-usedefaultlisteners", "false", suite.toString()}));
    remote.run();

    Assert.assertEquals(AlwaysFails.invocations, expected);
  }
}
