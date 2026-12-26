package org.testng.remote.support;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.testng.ISuite;
import org.testng.ISuiteListener;
import org.testng.ITestRunnerFactory;
import org.testng.TestNG;
import org.testng.TestNGException;
import org.testng.TestRunner;
import org.testng.remote.IRemoteTestNG;
import org.testng.remote.TestNGArgs;
import org.testng.remote.strprotocol.GenericMessage;
import org.testng.remote.strprotocol.MessageHub;
import org.testng.remote.strprotocol.MessageSenders;
import org.testng.remote.strprotocol.SuiteMessage;
import org.testng.reporters.JUnitXMLReporter;
import org.testng.reporters.TestHTMLReporter;
import org.testng.xml.Parser;
import org.testng.xml.XmlSuite;
import org.testng.xml.XmlTest;

/**
 * Runs the TestNG versions from 4.4.7 to 5.14.
 *
 * <p>Their API changed a lot, so this class does not extend {@link TestNG}, unlike the other
 * adapters. It calls directly what all these versions have, and the rest by reflection.
 */
public class RemoteTestNG4_4 implements IRemoteTestNG {

  private String m_host;
  private Integer m_port;
  private Integer m_serPort;
  private String m_protocol;
  private boolean m_debug;
  private boolean m_dontExit;
  private boolean m_ack;
  private TestNGArgs m_args;

  @Override
  public void dontExit(boolean dontExit) {
    m_dontExit = dontExit;
  }

  @Override
  public void setDebug(boolean debug) {
    m_debug = debug;
  }

  @Override
  public void setAck(boolean ack) {
    m_ack = ack;
  }

  @Override
  public void setHost(String host) {
    m_host = host == null || host.isEmpty() ? "localhost" : host;
  }

  @Override
  public void setSerPort(Integer serPort) {
    m_serPort = serPort;
  }

  @Override
  public void setProtocol(String protocol) {
    m_protocol = protocol;
  }

  @Override
  public void setPort(Integer port) {
    m_port = port;
  }

  /** Accepts suite files, and only the options that all these versions have. */
  @Override
  public void configure(TestNGArgs args) {
    args.allowOnly("-d", "-groups", "-excludegroups", "-log", "-usedefaultlisteners");
    if (args.suiteFiles.isEmpty()) {
      throw new TestNGException("With this version of TestNG, you need to specify a suite file");
    }
    m_args = args;
  }

  @Override
  public void run() {
    MessageHub hub =
        new MessageHub(MessageSenders.create(m_protocol, m_host, m_serPort, m_port, m_ack));
    hub.setDebug(m_debug);
    int exitCode = 0;
    try {
      hub.connect();

      // Read the files after the connection: in debug mode, the client creates them late.
      List<XmlSuite> suites = parseSuites();
      int testCount = 0;
      for (XmlSuite suite : suites) {
        testCount += suite.getTests().size();
      }
      GenericMessage message = new GenericMessage();
      message.setSuiteCount(suites.size());
      message.setTestCount(testCount);
      hub.sendMessage(message);

      createTestNG(suites, hub).run();
    } catch (Throwable cause) {
      exitCode = 1;
      cause.printStackTrace(System.err);
    } finally {
      hub.shutDown();
      if (!m_debug && !m_dontExit) {
        System.exit(exitCode);
      }
    }
  }

  private List<XmlSuite> parseSuites() throws Exception {
    List<XmlSuite> result = new ArrayList<>();
    // It returns one suite before 5.5, and a collection since.
    Method parse = Parser.class.getMethod("parse");
    for (String file : m_args.suiteFiles) {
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

  private TestNG createTestNG(List<XmlSuite> suites, MessageHub hub) throws Exception {
    TestNG result = new TestNG();
    boolean useDefaultListeners = !"false".equalsIgnoreCase(m_args.useDefaultListeners);
    if (!useDefaultListeners) {
      try {
        result.setUseDefaultListeners(false);
      } catch (NoSuchMethodError e) {
        // before 4.6
        throw TestNGArgs.unsupported("-usedefaultlisteners");
      }
    }
    if (m_args.outputDirectory != null) {
      result.setOutputDirectory(m_args.outputDirectory);
    }
    if (m_args.groups != null) {
      result.setGroups(m_args.groups);
    }
    if (m_args.excludedGroups != null) {
      // private in 4.4.7
      invokeHidden(result, "setExcludedGroups", String.class, m_args.excludedGroups);
    }
    if (m_args.verbose != null) {
      result.setVerbose(m_args.verbose);
    }
    result.setXmlSuites(suites);
    result.addListener((ISuiteListener) new RemoteSuiteListener(hub));

    ITestRunnerFactory factory = createTestRunnerFactory(hub, useDefaultListeners);
    // private or protected, depending on the version
    invokeHidden(result, "setTestRunnerFactory", ITestRunnerFactory.class, factory);
    return result;
  }

  /** A proxy, because the parameters of the only method changed in 5.12. */
  private static ITestRunnerFactory createTestRunnerFactory(
      MessageHub hub, boolean useDefaultListeners) {
    return (ITestRunnerFactory) Proxy.newProxyInstance(
        RemoteTestNG4_4.class.getClassLoader(),
        new Class<?>[] {ITestRunnerFactory.class},
        (proxy, method, args) -> {
          if (method.getDeclaringClass() == Object.class) {
            return method.invoke(hub, args);
          }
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
      SuiteMessage message;
      try {
        message = new SuiteMessage(suite, isStart);
      } catch (NoSuchMethodError e) {
        // before 5.13: the suite cannot count its methods
        message = new SuiteMessage(suite.getName(), isStart, 0);
      }
      m_hub.sendMessage(message);
    }
  }
}
