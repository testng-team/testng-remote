package org.testng.remote.support;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Does the work of <code>SuiteRunner</code>: see {@link RemoteTestNG2_0}. */
class RunningSuite2_0 {

  private final Object m_xmlSuite;
  private final String m_outputDirectory;
  // the ISuite of TestNG
  private final Object m_suite;
  private final List<Object> m_runners = new ArrayList<>();
  private final Map<String, Object> m_results = new HashMap<>();

  RunningSuite2_0(Object xmlSuite, String outputDirectory) throws ClassNotFoundException {
    m_xmlSuite = xmlSuite;
    m_outputDirectory = outputDirectory;
    m_suite = Engine2_0.implement("ISuite", (proxy, method, args) -> answer(method, args));
  }

  String getName() throws Exception {
    return (String) Engine2_0.get("xml.XmlSuite", m_xmlSuite, "getName");
  }

  void run(Object xmlTest, RemoteTestListener2_0 listener) throws Exception {
    Object runner = Engine2_0.type("TestRunnerImpl")
        .getConstructor(Engine2_0.type("ISuite"), Engine2_0.type("xml.XmlTest"), String.class)
        .newInstance(m_suite, xmlTest, m_outputDirectory);
    m_runners.add(runner);
    if (Engine2_0.hasType("ITestRunnerFactory")) {
      // Since 2.1, the runner does not add them itself.
      addListener(runner, newInstance("reporters.TestHTMLReporter"));
      addListener(runner, newInstance("reporters.JUnitXMLReporter"));
    }
    addListener(runner, Engine2_0.implement("ITestListener", listener));

    Engine2_0.get("TestRunner", runner, "run");

    Object result = Engine2_0.type("SuiteResult")
        .getConstructor(Engine2_0.type("xml.XmlSuite"), Engine2_0.type("ITestContext"))
        .newInstance(m_xmlSuite, runner);
    m_results.put((String) Engine2_0.get("xml.XmlTest", xmlTest, "getName"), result);
  }

  /** Writes the HTML report of the suite, as TestNG does. */
  void writeReport() throws Exception {
    // A missing type or method is not a failed report: look them up outside the try.
    Constructor<?> reporter = Engine2_0.type("reporters.SuiteHTMLReporter").getConstructor();
    Method onFinish =
        Engine2_0.type("ISuiteListener").getMethod("onFinish", Engine2_0.type("ISuite"));
    String name = getName();
    try {
      Engine2_0.invoke(Engine2_0.newInstance(reporter), onFinish, m_suite);
    } catch (Exception e) {
      // A failed report must not stop the other suites.
      // Tester.groovy looks for this line.
      System.err.println("Failed to write the report of suite " + name);
      e.printStackTrace(System.err);
    }
  }

  Collection<Object> getInvokedMethods() throws Exception {
    List<Object> result = new ArrayList<>();
    for (Object runner : m_runners) {
      result.addAll((Collection<?>) Engine2_0.get("TestRunner", runner, "getInvokedMethods"));
    }
    return result;
  }

  private Map<String, Collection<Object>> getMethodsByGroups() throws Exception {
    Map<String, Collection<Object>> result = new HashMap<>();
    for (Object runner : m_runners) {
      for (Object method : (Object[]) Engine2_0.get("TestRunner", runner, "getTestMethods")) {
        String[] groups = (String[]) RemoteTestListener2_0.ofMethod(method, "getGroups");
        for (String group : groups) {
          result.computeIfAbsent(group, key -> new ArrayList<>()).add(method);
        }
      }
    }
    return result;
  }

  private Object answer(Method method, Object[] args) throws Exception {
    switch (method.getName()) {
      case "getName":
        return getName();
      case "getResults":
        return m_results;
      case "getOutputDirectory":
        return m_outputDirectory;
      case "isParallel":
        return Engine2_0.get("xml.XmlSuite", m_xmlSuite, "isParallel");
      case "getParameter":
        return Engine2_0.invoke(m_xmlSuite,
            Engine2_0.type("xml.XmlSuite").getMethod("getParameter", String.class), args);
      case "getMethodsByGroups":
        return getMethodsByGroups();
      case "getInvokedMethods":
        return getInvokedMethods();
      default:
        throw new UnsupportedOperationException(method.toString());
    }
  }

  private static void addListener(Object runner, Object listener) throws Exception {
    Method add =
        Engine2_0.type("TestRunner").getMethod("addTestListener", Engine2_0.type("ITestListener"));
    Engine2_0.invoke(runner, add, listener);
  }

  private static Object newInstance(String type) throws Exception {
    return Engine2_0.type(type).getConstructor().newInstance();
  }
}
