package org.testng.remote.support;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.testng.remote.TestNGArgs;

import test.remote.sample.FirstConfigurationFails;

public class ConfigFailurePolicyTest {

  @DataProvider
  public Object[][] policies() {
    return new Object[][] {
      {null, 0},
      {"skip", 0},
      {"continue", 1},
    };
  }

  @Test(dataProvider = "policies")
  public void appliesThePolicy(String policy, int expectedTests) throws IOException {
    FirstConfigurationFails.configurations = 0;
    FirstConfigurationFails.tests = 0;
    Path directory = Files.createTempDirectory("with space");
    Path suite = directory.resolve("suite.xml");
    Files.write(suite, ("<!DOCTYPE suite SYSTEM \"http://testng.org/testng-1.0.dtd\">"
        + "<suite name=\"s\"><test name=\"t\"><classes><class name=\""
        + FirstConfigurationFails.class.getName() + "\"/></classes></test></suite>").getBytes());

    RemoteTestNG4_4 remote = new RemoteTestNG4_4();
    remote.dontExit(true);
    remote.setProtocol("stdout");
    remote.setSerPort(1);
    List<String> args = new ArrayList<>();
    if (policy != null) {
      args.addAll(Arrays.asList("-configfailurepolicy", policy));
    }
    args.addAll(Arrays.asList(
        "-d", directory.toString(), "-usedefaultlisteners", "false", suite.toString()));
    remote.configure(TestNGArgs.parse(args.toArray(new String[0])));
    remote.run();

    // run() only prints its errors, so check that the suite did run.
    Assert.assertTrue(FirstConfigurationFails.configurations > 0, "the suite did not run");

    Assert.assertEquals(FirstConfigurationFails.tests, expectedTests);
  }
}
