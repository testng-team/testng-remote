package com.beust.testng;

/** A stub of TestNG 2.x for the tests. */
public class TestRunner implements ITestContext {
  public void run() {}

  public void addTestListener(ITestListener listener) {}

  public java.util.Collection<Object> getInvokedMethods() {
    return java.util.Collections.emptyList();
  }

  public Object[] getTestMethods() {
    return new Object[0];
  }
}
