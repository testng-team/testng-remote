package org.testng.remote.support;

import org.testng.ITestRunnerFactory;
import org.testng.remote.AbstractRemoteTestNG;
import org.testng.remote.strprotocol.MessageHub;

import java.util.Arrays;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Runs TestNG 7.9 to 7.12. The adapter for 7.13 and later extends this class.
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
    System.setProperty(key, preferentialPackages(System.getProperty(key)));
  }

  // Keeps the user's packages, or TestNG's default for IntelliJ.
  static String preferentialPackages(String current) {
    String packages = current == null ? "com.intellij.rt.*" : current;
    // TestNG matches by substring, so a blank entry would match every listener.
    return Stream.concat(
            Arrays.stream(packages.split(",")).filter(name -> !name.isBlank()),
            Stream.of(RemoteTestListener7_9.class.getPackageName() + ".*"))
        .collect(Collectors.joining(","));
  }
}
