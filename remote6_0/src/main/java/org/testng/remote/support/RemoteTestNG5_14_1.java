package org.testng.remote.support;

import org.testng.remote.TestNGArgs;

/** Runs TestNG 5.14.1 to 5.14.9. */
public class RemoteTestNG5_14_1 extends RemoteTestNG6_0 {

  /** Refuses the group options: these versions ignore them with suite files and test jars. */
  @Override
  public void configure(TestNGArgs args) {
    if (args.groups != null) {
      throw TestNGArgs.unsupported("-groups");
    }
    if (args.excludedGroups != null) {
      throw TestNGArgs.unsupported("-excludegroups");
    }
    super.configure(args);
  }
}
