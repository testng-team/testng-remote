package org.testng.remote.support;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import org.testng.remote.TestNGArgs;
import org.testng.remote.strprotocol.MessageHub;
import org.testng.remote.strprotocol.SuiteMessage;

/**
 * Runs TestNG 2.0 and 2.1.
 *
 * <p>Their package is <code>com.beust.testng</code>, and they are not on Maven Central. So this
 * adapter calls them only by reflection, with {@link Engine2_0}.
 *
 * <p>In 2.0, the constructor of <code>SuiteRunner</code> runs the tests at once, before anyone can add
 * a listener. So this class creates the test runners itself, for both versions.
 */
public class RemoteTestNG2_0 extends SuiteFileRemoteTestNG<Object> {

  private static final String DEFAULT_OUTPUT_DIRECTORY = "test-output";

  public RemoteTestNG2_0() {
    super("-d", "-log");
  }

  @Override
  protected List<Object> parseSuites(List<String> files) throws Exception {
    List<Object> result = new ArrayList<>();
    for (String file : files) {
      Object parser = Engine2_0.type("xml.Parser").getConstructor(String.class).newInstance(file);
      result.add(Engine2_0.get("xml.Parser", parser, "parse"));
    }
    return result;
  }

  @Override
  protected int countTests(Object suite) throws Exception {
    return getTests(suite).size();
  }

  @Override
  protected void runSuites(List<Object> suites, TestNGArgs args, MessageHub hub) throws Exception {
    String directory =
        args.outputDirectory == null ? DEFAULT_OUTPUT_DIRECTORY : args.outputDirectory;
    for (Object suite : suites) {
      if (args.verbose != null) {
        Engine2_0.type("xml.XmlSuite")
            .getMethod("setVerbose", Integer.class)
            .invoke(suite, args.verbose);
      }
      runSuite(suite, new File(directory).getAbsolutePath(), hub);
    }
  }

  private static void runSuite(Object suite, String directory, MessageHub hub) throws Exception {
    RunningSuite2_0 runningSuite = new RunningSuite2_0(suite, directory);
    String name = runningSuite.getName();
    hub.sendMessage(new SuiteMessage(name, true, 0));
    try {
      for (Object test : getTests(suite)) {
        String testName = (String) Engine2_0.get("xml.XmlTest", test, "getName");
        runningSuite.run(test, new RemoteTestListener2_0(name, testName, hub));
      }
    } finally {
      hub.sendMessage(new SuiteMessage(name, false, runningSuite.getInvokedMethods().size()));
    }
    try {
      runningSuite.writeReport();
    } catch (Exception e) {
      // A failed report must not stop the other suites.
      // Tester.groovy looks for this line.
      System.err.println("Failed to write the report of suite " + name);
      e.printStackTrace(System.err);
    }
  }

  private static List<?> getTests(Object suite) throws Exception {
    return (List<?>) Engine2_0.get("xml.XmlSuite", suite, "getTests");
  }
}
