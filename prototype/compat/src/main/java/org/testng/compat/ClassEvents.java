package org.testng.compat;

import org.testng.ITestClass;
import org.testng.ITestNGListener;

/**
 * The events of the test classes. TestNG 6.9.10 sends them for each method, with other parameters, and
 * the bridge ignores these. So a listener gets the events since 6.9.13.
 */
public interface ClassEvents extends ITestNGListener {

  default void onBeforeClass(ITestClass testClass) {}

  default void onAfterClass(ITestClass testClass) {}
}
