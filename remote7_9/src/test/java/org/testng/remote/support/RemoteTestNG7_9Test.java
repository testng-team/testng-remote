package org.testng.remote.support;

import org.testng.Assert;
import org.testng.ITestResult;
import org.testng.ITestRunnerFactory;
import org.testng.SkipException;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.testng.remote.RemoteTestNG;
import org.testng.remote.strprotocol.IMessage;
import org.testng.remote.strprotocol.MessageHelper;
import org.testng.remote.strprotocol.SuiteMessage;
import org.testng.remote.strprotocol.TestMessage;
import org.testng.remote.strprotocol.TestResultMessage;
import org.testng.xml.XmlClass;
import org.testng.xml.XmlInclude;
import org.testng.xml.XmlSuite;
import org.testng.xml.XmlTest;

import test.remote.MessageServer;
import test.remote.sample.ExcludedMethodSample;
import test.remote.sample.FailingConfigurationSample;
import test.remote.sample.ParallelSample;
import test.remote.sample.PassingSample;
import test.remote.sample.RescuedFailureSample;
import test.remote.sample.RescuingListener;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public class RemoteTestNG7_9Test {

  @Test(timeOut = 60_000)
  public void eachResultCarriesTheNameOfItsOwnTest() throws Exception {
    List<String> events = run(new RemoteTestNG7_9(), XmlSuite.ParallelMode.NONE);

    Assert.assertEquals(events, Arrays.asList(
        "first started",
        "first passes " + ITestResult.STARTED,
        "first passes " + ITestResult.SUCCESS,
        "first finished",
        "second started",
        "second setUp " + ITestResult.FAILURE,
        "second isSkipped " + ITestResult.STARTED,
        "second isSkipped " + ITestResult.SKIP,
        "second finished"));
  }

  @Test(timeOut = 60_000)
  public void parallelTestsDoNotMixTheirResults() throws Exception {
    List<String> sequential = run(new RemoteTestNG7_9(), XmlSuite.ParallelMode.NONE);
    List<String> parallel = run(new RemoteTestNG7_9(), XmlSuite.ParallelMode.TESTS);

    Assert.assertEquals(sequential.size(), 9);
    Collections.sort(sequential);
    Collections.sort(parallel);
    Assert.assertEquals(parallel, sequential);
  }

  @Test(timeOut = 60_000)
  public void aCustomFactoryIsCalledForEachTest() throws Exception {
    List<String> created = Collections.synchronizedList(new ArrayList<>());
    RemoteTestNG7_9 remote = new RemoteTestNG7_9() {
      @Override
      protected ITestRunnerFactory buildTestRunnerFactory() {
        return (suite, test, listeners, classListeners) -> {
          created.add(test.getName());
          throw new IllegalStateException("expected by the test");
        };
      }
    };

    run(remote, XmlSuite.ParallelMode.NONE);

    Assert.assertEquals(created, Collections.singletonList("first"));
  }

  @Test(timeOut = 60_000)
  public void noResultIsLostWhenManyMethodsRunInParallel() throws Exception {
    XmlSuite suite = new XmlSuite();
    suite.setName("suite");
    suite.setParallel(XmlSuite.ParallelMode.TESTS);
    suite.setThreadCount(4);
    List<String> expected = new ArrayList<>();
    for (int t = 0; t < 4; t++) {
      String name = "test" + t;
      addTest(suite, name, ParallelSample.class);
      expected.add(name + " started");
      expected.add(name + " finished");
      for (int i = 0; i < ParallelSample.INVOCATIONS; i++) {
        expected.add(name + " passes " + ITestResult.STARTED);
        expected.add(name + " passes " + ITestResult.SUCCESS);
      }
    }

    List<String> events = run(new RemoteTestNG7_9(), suite);

    Collections.sort(expected);
    Collections.sort(events);
    Assert.assertEquals(events, expected);
  }

  @Test(timeOut = 60_000)
  public void anExcludedMethodDoesNotStopTheRun() throws Exception {
    XmlClass included = new XmlClass(ExcludedMethodSample.class);
    included.setIncludedMethods(Collections.singletonList(new XmlInclude("included")));
    XmlSuite suite = new XmlSuite();
    suite.setName("suite");
    XmlTest test = new XmlTest(suite);
    test.setName("test");
    test.setXmlClasses(Collections.singletonList(included));

    List<String> events = run(new RemoteTestNG7_9(), suite);

    String excluded = ExcludedMethodSample.class.getName() + ".excluded";
    Assert.assertEquals(events, Arrays.asList(
        "suite excludes [" + excluded + "]",
        "test started",
        "test included " + ITestResult.STARTED,
        "test included " + ITestResult.SUCCESS,
        "test finished",
        "suite excludes [" + excluded + "]"));
  }

  @DataProvider
  public Object[][] listenerRegistrations() {
    String listener = RescuingListener.class.getName();
    return new Object[][] {
      {"", Arrays.asList("-listener", listener)},
      {"<listeners><listener class-name='" + listener + "'/></listeners>", Collections.emptyList()},
    };
  }

  // Needs a new JVM: TestNG reads the listener order settings only once.
  @Test(timeOut = 60_000, dataProvider = "listenerRegistrations")
  public void reportsTheStatusThatAUserListenerSets(String listenersXml, List<String> options)
      throws Exception {
    // Set in the 7.4 and 7.5 runs, whose releases belong to an older adapter.
    if (System.getProperty("testng.routed.here") != null) {
      throw new SkipException("RemoteTestNG rejects this release without the older adapters");
    }
    Path suite = Files.createTempFile("suite", ".xml");
    Files.writeString(suite, "<suite name='suite'>" + listenersXml + "<test name='test'><classes>"
        + "<class name='" + RescuedFailureSample.class.getName() + "'/></classes></test></suite>");
    Process process = null;
    try (MessageServer server = new MessageServer()) {
      List<String> command = new ArrayList<>(Arrays.asList(
          Path.of(System.getProperty("java.home"), "bin", "java").toString(),
          "-cp", System.getProperty("java.class.path"),
          RemoteTestNG.class.getName(),
          "-serport", String.valueOf(server.getPort()), "-protocol", "json",
          "-usedefaultlisteners", "false"));
      command.addAll(options);
      command.add(suite.toString());
      process = new ProcessBuilder(command).inheritIO().start();

      List<Integer> results = new ArrayList<>();
      for (IMessage message : server.receiveAll(MessageServer.Protocol.JSON)) {
        if (message instanceof TestResultMessage) {
          results.add(((TestResultMessage) message).getResult() - MessageHelper.TEST_RESULT);
        }
      }

      Assert.assertEquals(results, Arrays.asList(ITestResult.STARTED, ITestResult.SUCCESS));
    } finally {
      if (process != null) {
        process.destroy();
      }
      Files.delete(suite);
    }
  }

  private static List<String> run(RemoteTestNG7_9 remote, XmlSuite.ParallelMode parallel)
      throws Exception {
    return run(remote, createSuite(parallel));
  }

  private static List<String> run(RemoteTestNG7_9 remote, XmlSuite suite) throws Exception {
    ExecutorService executor = Executors.newSingleThreadExecutor();
    try (MessageServer server = new MessageServer()) {
      remote.setXmlSuites(Collections.singletonList(suite));
      remote.setUseDefaultListeners(false);
      remote.dontExit(true);
      remote.setHost("localhost");
      remote.setSerPort(server.getPort());
      remote.setProtocol("json");
      Future<?> run = executor.submit(remote::run);

      List<String> events = new ArrayList<>();
      for (IMessage message : server.receiveAll(MessageServer.Protocol.JSON)) {
        if (message instanceof SuiteMessage) {
          SuiteMessage suiteMessage = (SuiteMessage) message;
          if (!suiteMessage.getExcludedMethods().isEmpty()) {
            events.add(suiteMessage.getSuiteName() + " excludes " + suiteMessage.getExcludedMethods());
          }
        } else if (message instanceof TestMessage) {
          TestMessage test = (TestMessage) message;
          events.add(test.getTestName() + (test.isMessageOnStart() ? " started" : " finished"));
        } else if (message instanceof TestResultMessage) {
          TestResultMessage result = (TestResultMessage) message;
          events.add(result.getName() + " " + result.getMethod() + " "
              + (result.getResult() - MessageHelper.TEST_RESULT));
        }
      }
      run.get(30, TimeUnit.SECONDS);
      return events;
    } finally {
      executor.shutdownNow();
    }
  }

  private static XmlSuite createSuite(XmlSuite.ParallelMode parallel) {
    XmlSuite suite = new XmlSuite();
    suite.setName("suite");
    suite.setParallel(parallel);
    addTest(suite, "first", PassingSample.class);
    addTest(suite, "second", FailingConfigurationSample.class);
    return suite;
  }

  private static void addTest(XmlSuite suite, String name, Class<?> testClass) {
    XmlTest test = new XmlTest(suite);
    test.setName(name);
    test.setXmlClasses(Collections.singletonList(new XmlClass(testClass)));
  }
}
