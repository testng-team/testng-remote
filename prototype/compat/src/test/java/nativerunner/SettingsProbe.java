package nativerunner;

import org.testng.TestNG;
import org.testng.compat.TestNGSetup;

/** Calls one setter, and tells what happened with a string, for the tests with other class loaders. */
public class SettingsProbe {

  private SettingsProbe() {}

  /** Returns <code>ok</code>, or the simple name of the exception. */
  public static String apply(String setting, String value) throws Exception {
    TestNGSetup setup = TestNGSetup.of(new TestNG(false));
    try {
      switch (setting) {
        case "parallel":
          setup.setParallel(value);
          break;
        case "configFailurePolicy":
          setup.setConfigFailurePolicy(value);
          break;
        case "groupByInstances":
          setup.setGroupByInstances(Boolean.parseBoolean(value));
          break;
        case "threadPoolFactory":
          setup.setThreadPoolFactory(TestNG.class.getClassLoader().loadClass(value));
          break;
        case "listeners":
          for (int i = 0; i < Integer.parseInt(value); i++) {
            setup.addListener(new ReportingListener(event -> {}));
          }
          break;
        default:
          throw new AssertionError(setting);
      }
      return "ok";
    } catch (RuntimeException e) {
      return e.getClass().getSimpleName();
    }
  }
}
