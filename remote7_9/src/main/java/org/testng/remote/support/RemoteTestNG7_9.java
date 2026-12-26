package org.testng.remote.support;

import org.testng.ITestRunnerFactory;
import org.testng.remote.AbstractRemoteTestNG;
import org.testng.remote.strprotocol.MessageHub;

/**
 * Runs TestNG 7.9 and later.
 *
 * <p>This class does not create any <code>TestRunner</code>. The constructors of
 * <code>TestRunner</code> and <code>TestNG.getConfiguration()</code> use internal types of TestNG,
 * so a later version can remove them.
 */
public class RemoteTestNG7_9 extends AbstractRemoteTestNG {

  @Override
  protected void initialize() {
    initializeEverything();
  }

  /**
   * Returns the factory to use in place of the one of TestNG, or <code>null</code>, the default, to
   * keep the current one.
   */
  @Override
  protected ITestRunnerFactory buildTestRunnerFactory() {
    return m_customTestRunnerFactory;
  }

  @Override
  protected void installTestListener(MessageHub smsh) {
    ITestRunnerFactory customFactory = buildTestRunnerFactory();
    if (customFactory != null) {
      setTestRunnerFactory(customFactory);
    }
    callRemoteListenersLast();
    addListener(new RemoteTestListener7_9(smsh));
  }

  // User listeners can change a result, so TestNG must call ours after them.
  // TestNG reads this property once, before the run.
  private static void callRemoteListenersLast() {
    String key = "testng.preferential.listeners.package";
    // Keep the user's packages, or TestNG's default for IntelliJ.
    String packages = System.getProperty(key, "com.intellij.rt.*");
    System.setProperty(key, packages + "," + RemoteTestListener7_9.class.getPackageName() + ".*");
  }
}
