package org.testng.compat;

import org.testng.ITestNGListener;
import org.testng.ITestResult;

/**
 * The events of the configuration methods, for all the versions of TestNG.
 *
 * <p>TestNG moved its own interface between packages (6.2), split it in two (6.2) and merged it again
 * (7.0). A listener that implements this one does not depend on that.
 */
public interface ConfigurationEvents extends ITestNGListener {

  /** TestNG sends this event since 6.2. */
  default void beforeConfiguration(ITestResult result) {}

  default void onConfigurationSuccess(ITestResult result) {}

  default void onConfigurationFailure(ITestResult result) {}

  default void onConfigurationSkip(ITestResult result) {}
}
