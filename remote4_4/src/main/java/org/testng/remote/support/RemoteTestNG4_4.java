package org.testng.remote.support;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.testng.ISuite;
import org.testng.ISuiteListener;
import org.testng.ITestRunnerFactory;
import org.testng.TestNG;
import org.testng.TestNGException;
import org.testng.TestRunner;
import org.testng.remote.TestNGArgs;
import org.testng.remote.strprotocol.MessageHub;
import org.testng.remote.strprotocol.SuiteMessage;
import org.testng.reporters.JUnitXMLReporter;
import org.testng.reporters.TestHTMLReporter;
import org.testng.xml.Parser;
import org.testng.xml.XmlSuite;
import org.testng.xml.XmlTest;

/**
 * Runs the TestNG versions from 2.4 to 5.14.
 *
 * <p>Their API changed a lot, so this class does not extend {@link TestNG}, unlike the adapters for
 * the newer versions. It calls directly what all these versions have, and the rest by reflection.
 */
public class RemoteTestNG4_4 extends SuiteFileRemoteTestNG<XmlSuite> {

  public RemoteTestNG4_4() {
    super("-d", "-groups", "-excludegroups", "-log", "-usedefaultlisteners",
        "-configfailurepolicy");
  }

  /** Refuses an unsupported option here, before the connection to the client. */
  @Override
  public void configure(TestNGArgs args) {
    super.configure(args);
    if (args.configFailurePolicy != null) {
      try {
        TestNG.class.getMethod("setConfigFailurePolicy", String.class);
      } catch (NoSuchMethodException e) {
        // before 5.13
        throw TestNGArgs.unsupported("-configfailurepolicy");
      }
    }
  }

  @Override
  protected int countTests(XmlSuite suite) {
    return suite.getTests().size();
  }

  @Override
  protected void runSuites(List<XmlSuite> suites, TestNGArgs args, MessageHub hub)
      throws Exception {
    createTestNG(suites, args, hub).run();
  }

  @Override
  protected List<XmlSuite> parseSuites(List<String> files) throws Exception {
    List<XmlSuite> result = new ArrayList<>();
    // It returns one suite before 5.5, and a collection since.
    Method parse = Parser.class.getMethod("parse");
    for (String file : files) {
      Object suites = invoke(parse, new Parser(file));
      if (suites instanceof XmlSuite) {
        result.add((XmlSuite) suites);
      } else {
        for (Object suite : (Collection<?>) suites) {
          result.add((XmlSuite) suite);
        }
      }
    }
    return result;
  }

  private static TestNG createTestNG(List<XmlSuite> suites, TestNGArgs args, MessageHub hub)
      throws Exception {
    TestNG result = new TestNG();
    boolean useDefaultListeners = !"false".equalsIgnoreCase(args.useDefaultListeners);
    if (!useDefaultListeners) {
      try {
        result.setUseDefaultListeners(false);
      } catch (NoSuchMethodError e) {
        // before 4.6
        throw TestNGArgs.unsupported("-usedefaultlisteners");
      }
    }
    if (args.outputDirectory != null) {
      result.setOutputDirectory(args.outputDirectory);
    }
    if (args.groups != null) {
      result.setGroups(args.groups);
    }
    if (args.excludedGroups != null) {
      try {
        // private in 4.4.7
        invokeHidden(result, "setExcludedGroups", String.class, args.excludedGroups);
      } catch (NoSuchMethodException e) {
        // before 4.4.7
        throw TestNGArgs.unsupported("-excludegroups");
      }
    }
    if (args.verbose != null) {
      try {
        result.setVerbose(args.verbose);
      } catch (NoSuchMethodError e) {
        // before 4.0
        for (XmlSuite suite : suites) {
          suite.setVerbose(args.verbose);
        }
      }
    }
    if (args.configFailurePolicy != null) {
      // configure() checked that this version has the method
      result.setConfigFailurePolicy(args.configFailurePolicy);
    }
    setXmlSuites(result, suites);
    // Before 4.0, only this method exists.
    result.addListener((Object) new RemoteSuiteListener(hub));

    ITestRunnerFactory factory = createTestRunnerFactory(hub, useDefaultListeners);
    // private or protected, depending on the version
    invokeHidden(result, "setTestRunnerFactory", ITestRunnerFactory.class, factory);
    return result;
  }

  private static void setXmlSuites(TestNG testNG, List<XmlSuite> suites) throws Exception {
    try {
      testNG.setXmlSuites(suites);
    } catch (NoSuchMethodError e) {
      // before 4.4.7
      Field field = TestNG.class.getDeclaredField("m_suites");
      field.setAccessible(true);
      field.set(testNG, suites);
    }
  }

  /** A proxy, because the parameters of the only method changed in 5.12. */
  private static ITestRunnerFactory createTestRunnerFactory(
      MessageHub hub, boolean useDefaultListeners) {
    return Proxies.implement(ITestRunnerFactory.class,
        (proxy, method, args) -> {
          ISuite suite = (ISuite) args[0];
          XmlTest test = (XmlTest) args[1];
          TestRunner runner = createTestRunner(suite, test, args.length > 2 ? args[2] : null);
          if (useDefaultListeners) {
            runner.addTestListener(new TestHTMLReporter());
            runner.addTestListener(new JUnitXMLReporter());
          }
          addRemoteListener(runner, suite, test, hub);
          return runner;
        });
  }

  private static TestRunner createTestRunner(ISuite suite, XmlTest test, Object invokedListeners)
      throws Exception {
    for (Constructor<?> constructor : TestRunner.class.getConstructors()) {
      Class<?>[] types = constructor.getParameterTypes();
      boolean isShort = types.length == 2 || types[2] == boolean.class;
      if (!isShort) {
        continue;
      }
      Object[] args = new Object[types.length];
      args[0] = suite;
      args[1] = test;
      if (types.length > 2) {
        // since 5.7: skipFailedInvocationCounts, which the runner also reads from the test
        args[2] = false;
      }
      if (types.length > 3) {
        args[3] = invokedListeners;
      }
      try {
        return (TestRunner) constructor.newInstance(args);
      } catch (InvocationTargetException e) {
        throw asException(e);
      }
    }
    throw new TestNGException("Cannot create a TestRunner with this version of TestNG");
  }

  private static void addRemoteListener(
      TestRunner runner, ISuite suite, XmlTest test, MessageHub hub) {
    try {
      // TestNG reports the configuration methods since 5.5.
      Class.forName("org.testng.internal.IConfigurationListener");
    } catch (ClassNotFoundException e) {
      runner.addTestListener(new RemoteTestListener4_4(suite, test, hub));
      return;
    }
    RemoteConfigurationListener4_4.addTo(runner, suite, test, hub);
  }

  private static void invokeHidden(Object target, String name, Class<?> type, Object value)
      throws Exception {
    Method method = TestNG.class.getDeclaredMethod(name, type);
    method.setAccessible(true);
    invoke(method, target, value);
  }

  private static Object invoke(Method method, Object target, Object... args) throws Exception {
    try {
      return method.invoke(target, args);
    } catch (InvocationTargetException e) {
      throw asException(e);
    }
  }

  private static Exception asException(InvocationTargetException e) {
    Throwable cause = e.getCause();
    if (cause instanceof Error) {
      throw (Error) cause;
    }
    return (Exception) cause;
  }

  private static class RemoteSuiteListener implements ISuiteListener {
    private final MessageHub m_hub;

    RemoteSuiteListener(MessageHub hub) {
      m_hub = hub;
    }

    @Override
    public void onStart(ISuite suite) {
      send(suite, true);
    }

    @Override
    public void onFinish(ISuite suite) {
      send(suite, false);
    }

    private void send(ISuite suite, boolean isStart) {
      m_hub.sendMessage(new SuiteMessage(suite, isStart));
    }
  }
}
