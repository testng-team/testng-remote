package org.testng.remote.support;

import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.testng.remote.TestNGArgs;
import org.testng.shaded.osgi.framework.Version;

public class RemoteTestNGFactory5_14_1Test {

  @DataProvider
  public Object[][] groupOptions() {
    return new Object[][] {{"-groups"}, {"-excludegroups"}};
  }

  @Test(dataProvider = "groupOptions", expectedExceptions = RuntimeException.class,
      expectedExceptionsMessageRegExp = "(?s).*does not support the option -(exclude)?groups")
  public void refusesGroupOption(String option) {
    new RemoteTestNGFactory5_14_1().createRemoteTestNG()
        .configure(TestNGArgs.parse(new String[] {option, "a", "suite.xml"}));
  }

  @Test
  public void acceptsTheVersionsThatIgnoreGroups() {
    assertFactory("5.14.1", true, false);
    assertFactory("5.14.9", true, false);
    assertFactory("5.14.10", false, true);
  }

  private static void assertFactory(String version, boolean ignoresGroups, boolean filters) {
    Version v = new Version(version);
    Assert.assertEquals(new RemoteTestNGFactory5_14_1().accept(v), ignoresGroups, version);
    Assert.assertEquals(new RemoteTestNGFactory6_0().accept(v), filters, version);
  }
}
