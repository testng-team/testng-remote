package org.testng.remote.support;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.testng.remote.TestNGArgs;

import test.remote.sample.FirstConfigurationFails;

public class ConfigFailurePolicyTest {

  @DataProvider
  public Object[][] policies() {
    return new Object[][] {
      {"", 0},
      {"-configfailurepolicy skip ", 0},
      {"-configfailurepolicy continue ", 1},
    };
  }

  @Test(dataProvider = "policies")
  public void appliesThePolicy(String option, int expectedTests) throws IOException {
    FirstConfigurationFails.configurations = 0;
    FirstConfigurationFails.tests = 0;
    Path directory = Files.createTempDirectory("policy");
    Path suite = directory.resolve("suite.xml");
    Files.write(suite, ("<!DOCTYPE suite SYSTEM \"http://testng.org/testng-1.0.dtd\">"
        + "<suite name=\"s\"><test name=\"t\"><classes><class name=\""
        + FirstConfigurationFails.class.getName() + "\"/></classes></test></suite>").getBytes());

    RemoteTestNG4_4 remote = new RemoteTestNG4_4();
    remote.dontExit(true);
    remote.setProtocol("stdout");
    remote.setSerPort(1);
    remote.configure(TestNGArgs.parse((option + "-d " + directory + " -usedefaultlisteners false "
        + suite).split(" ")));
    remote.run();

    Assert.assertEquals(FirstConfigurationFails.tests, expectedTests);
  }
}
