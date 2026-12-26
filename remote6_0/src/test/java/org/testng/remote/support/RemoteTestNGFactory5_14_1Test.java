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

  @DataProvider
  public Object[][] selections() {
    return new Object[][] {
      {"5.14.1", RemoteTestNGFactory5_14_1.class},
      {"5.14.9", RemoteTestNGFactory5_14_1.class},
      {"5.14.10", RemoteTestNGFactory6_0.class},
      {"6.0", RemoteTestNGFactory6_0.class},
      // an unknown version takes the newest adapter
      {null, RemoteTestNGFactory6_0.class},
    };
  }

  @Test(dataProvider = "selections")
  public void selectsTheFactory(String version, Class<?> expected) {
    Version v = version == null ? null : new Version(version);
    Assert.assertEquals(ServiceLoaderHelper.getFirst(v).getClass(), expected);
    Assert.assertEquals(ServiceLoaderHelper.getFirstQuietly(v).getClass(), expected);
  }
}
