package com.beust.testng.reporters;

/** A stub of TestNG 2.x for the tests. */
public class SuiteHTMLReporter implements com.beust.testng.ISuiteListener {
  public static final java.util.List<String> SUITES = new java.util.ArrayList<>();

  @Override
  public void onFinish(com.beust.testng.ISuite suite) {
    SUITES.add(suite.getName());
    throw new IllegalStateException("broken report");
  }
}
