package nativerunner;

import java.util.List;
import java.util.function.Consumer;
import org.testng.IMethodInterceptor;
import org.testng.ITestNGListener;
import org.testng.TestNG;
import org.testng.compat.JvmListenerOrder;
import org.testng.compat.TestNGSetup;
import org.testng.compat.UnsupportedFeatureException;

/**
 * A runner with the same needs as the one of Gradle 9.9: it configures TestNG, adds the listeners of
 * the user before its own one, and keeps for itself the filters, the reports and the errors.
 *
 * <p>It gives only strings, so that a caller can load it with another class loader.
 */
public class NativeRunner {

  private final ClassLoader m_applicationLoader;
  private final Consumer<String> m_report;

  public NativeRunner(ClassLoader applicationLoader, Consumer<String> report) {
    m_applicationLoader = applicationLoader;
    m_report = report;
  }

  public void run(
      List<String> classes, List<String> suites, List<String> listeners, String outputDirectory)
      throws Exception {
    // A worker owns its JVM.
    JvmListenerOrder.callBridgedListenersLast();
    TestNG testNG = new TestNG(false);
    testNG.setOutputDirectory(outputDirectory);
    testNG.setVerbose(0);
    testNG.setDefaultSuiteName("Native suite");
    testNG.setDefaultTestName("Native test");
    testNG.setExcludedGroups("excluded");

    TestNGSetup setup = TestNGSetup.of(testNG);
    setup.setConfigFailurePolicy("skip").setSuiteThreadPoolSize(1).setPreserveOrder(true);
    setup.setParallel("none");
    try {
      setup.setGroupByInstances(false);
    } catch (UnsupportedFeatureException e) {
      // false is the behavior of the versions without this setting
    }

    if (!suites.isEmpty()) {
      testNG.setTestSuites(suites);
    } else {
      Class<?>[] types = new Class<?>[classes.size()];
      for (int i = 0; i < types.length; i++) {
        types[i] = m_applicationLoader.loadClass(classes.get(i));
      }
      testNG.setTestClasses(types);
    }

    for (String name : listeners) {
      Object listener = m_applicationLoader.loadClass(name).getConstructor().newInstance();
      if (listener instanceof IMethodInterceptor) {
        testNG.setMethodInterceptor((IMethodInterceptor) listener);
      } else {
        setup.addListener((ITestNGListener) listener);
      }
    }
    setup.addListener(new ReportingListener(m_report));
    testNG.run();
    m_report.accept("status " + testNG.getStatus());
  }
}
