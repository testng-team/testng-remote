package org.testng.remote.support;

import org.testng.Assert;
import org.testng.TestNGException;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.testng.remote.TestNGArgs;

public class RemoteTestNG2_0ConfigureTest {

  @DataProvider
  public Object[][] accepted() {
    return new Object[][] {
      {"-d out suite.xml"},
      {"-log 2 suite.xml"},
      {"-verbose 2 suite.xml"},
      {"-debug -host localhost -port 1234 suite.xml"},
      {"first.xml second.xml"},
    };
  }

  @Test(dataProvider = "accepted")
  public void accepts(String commandLine) {
    configure(commandLine);
  }

  @DataProvider
  public Object[][] refused() {
    return new Object[][] {
      {"-testclass a.B suite.xml", "-testclass"},
      {"-methods a.B.c suite.xml", "-methods"},
      {"-groups a suite.xml", "-groups"},
      {"-usedefaultlisteners false suite.xml", "-usedefaultlisteners"},
      {"-d out", "a suite file"},
    };
  }

  @Test(dataProvider = "refused")
  public void refuses(String commandLine, String expectedInMessage) {
    try {
      configure(commandLine);
    } catch (TestNGException e) {
      Assert.assertTrue(e.getMessage().contains(expectedInMessage), e.getMessage());
      return;
    }
    Assert.fail("accepted " + commandLine);
  }

  private static void configure(String commandLine) {
    new RemoteTestNG2_0().configure(TestNGArgs.parse(commandLine.split(" ")));
  }
}
