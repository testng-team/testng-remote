package org.testng.remote.support;

import org.testng.ISuite;
import org.testng.ITestResult;
import org.testng.TestRunner;
import org.testng.internal.IConfigurationListener;
import org.testng.remote.strprotocol.MessageHub;
import org.testng.xml.XmlTest;

/** Also sends the configuration methods that fail or are skipped, for TestNG 5.5 and later. */
class RemoteConfigurationListener4_4 extends RemoteTestListener4_4
    implements IConfigurationListener {

  private RemoteConfigurationListener4_4(ISuite suite, XmlTest test, MessageHub hub) {
    super(suite, test, hub);
  }

  /** Here, so that {@link RemoteTestNG4_4} loads without the interface of TestNG 5.5. */
  static void addTo(TestRunner runner, ISuite suite, XmlTest test, MessageHub hub) {
    RemoteConfigurationListener4_4 listener = new RemoteConfigurationListener4_4(suite, test, hub);
    runner.addTestListener(listener);
    runner.addConfigurationListener(listener);
  }

  @Override
  public void onConfigurationSuccess(ITestResult result) {}

  @Override
  public void onConfigurationFailure(ITestResult result) {
    send(result);
  }

  @Override
  public void onConfigurationSkip(ITestResult result) {
    send(result);
  }
}
