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
import test.remote.sample.AnnotatedRescuedFailureSample;
import test.remote.sample.ExcludedMethodSample;
import test.remote.sample.FailingConfigurationSample;
import test.remote.sample.ParallelSample;
import test.remote.sample.PassingSample;
import test.remote.sample.RescuedFailureSample;
import test.remote.sample.RescuingConfigurationListener;
import test.remote.sample.RescuingListener;

import java.io.File;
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

  @Test
  public void keepsThePreferentialPackagesOfTheUser() {
    String remote = "org.testng.remote.support.*";

    Assert.assertEquals(
        RemoteTestNG7_9.preferentialPackages(null), "com.intellij.rt.*," + remote);
    Assert.assertEquals(
        RemoteTestNG7_9.preferentialPackages("com.acme.*,org.acme"), "com.acme.*,org.acme," + remote);
    Assert.assertEquals(RemoteTestNG7_9.preferentialPackages(""), remote);
    Assert.assertEquals(
        RemoteTestNG7_9.preferentialPackages(",com.acme.*, ,"), "com.acme.*," + remote);
  }

  @Test(timeOut = 60_000)
  public void eachResultCarriesTheNameOfItsOwnTest() throws Exception {
    List<String> events = run(newRemote(null), XmlSuite.ParallelMode.NONE);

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
    List<String> sequential = run(newRemote(null), XmlSuite.ParallelMode.NONE);
    List<String> parallel = run(newRemote(null), XmlSuite.ParallelMode.TESTS);

    Assert.assertEquals(sequential.size(), 9);
    Collections.sort(sequential);
    Collections.sort(parallel);
    Assert.assertEquals(parallel, sequential);
  }

  @Test(timeOut = 60_000)
  public void aCustomFactoryIsCalledForEachTest() throws Exception {
    List<String> created = Collections.synchronizedList(new ArrayList<>());
    RemoteTestNG7_9 remote = newRemote((suite, test, listeners, classListeners) -> {
      created.add(test.getName());
      throw new IllegalStateException("expected by the test");
    });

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

    List<String> events = run(newRemote(null), suite);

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

    List<String> events = run(newRemote(null), suite);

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
    List<Integer> rescued = Arrays.asList(ITestResult.STARTED, ITestResult.SUCCESS);
    List<String> none = Collections.emptyList();
    Class<?> failing = RescuedFailureSample.class;
    return new Object[][] {
      {"-listener", failing, "", Arrays.asList("-listener", listener), null, rescued},
      {"suite XML", failing, listenersXml(listener), none, null, rescued},
      {"@Listeners", AnnotatedRescuedFailureSample.class, "", none, null, rescued},
      {"ServiceLoader", failing, "", none, listener, rescued},
      // No result for the configuration, which did not fail after all.
      {"configuration", FailingConfigurationSample.class,
          listenersXml(RescuingConfigurationListener.class.getName()), none, null,
          Arrays.asList(ITestResult.STARTED, ITestResult.SKIP)},
      // A blank entry must not make every listener preferential.
      {"empty property", failing, listenersXml(listener), none, null, rescued},
    };
  }

  private static String listenersXml(String listener) {
    return "<listeners><listener class-name='" + listener + "'/></listeners>";
  }

  // Needs a new JVM: TestNG reads the listener order settings only once.
  @Test(timeOut = 60_000, dataProvider = "listenerRegistrations")
  public void reportsTheStatusThatAUserListenerSets(String registration, Class<?> sample,
      String listenersXml, List<String> options, String service, List<Integer> expected)
      throws Exception {
    // Set in the 7.4 and 7.5 runs, whose releases belong to an older adapter.
    if (System.getProperty("testng.routed.here") != null) {
      throw new SkipException("RemoteTestNG rejects this release without the older adapters");
    }
    Path directory = Files.createTempDirectory("listener");
    Path suite = directory.resolve("suite.xml");
    Path output = directory.resolve("output.log");
    Files.writeString(suite, "<suite name='suite'>" + listenersXml + "<test name='test'><classes>"
        + "<class name='" + sample.getName() + "'/></classes></test></suite>");
    Path services = directory.resolve("META-INF/services/org.testng.ITestNGListener");
    String classPath = System.getProperty("java.class.path");
    if (service != null) {
      Files.createDirectories(services.getParent());
      Files.writeString(services, service);
      classPath += File.pathSeparator + directory;
    }
    Process process = null;
    try (MessageServer server = new MessageServer()) {
      List<String> command = new ArrayList<>(Arrays.asList(
          Path.of(System.getProperty("java.home"), "bin", "java").toString(),
          "-cp", classPath,
          RemoteTestNG.class.getName(),
          "-serport", String.valueOf(server.getPort()), "-protocol", "json",
          "-usedefaultlisteners", "false"));
      command.addAll(options);
      if (registration.equals("empty property")) {
        command.add(1, "-Dtestng.preferential.listeners.package=");
      }
      command.add(suite.toString());
      // Surefire talks to this JVM through stdout, so keep the child off it.
      process = new ProcessBuilder(command)
          .redirectErrorStream(true)
          .redirectOutput(output.toFile())
          .start();

      List<Integer> results = new ArrayList<>();
      try {
        for (IMessage message : server.receiveAll(MessageServer.Protocol.JSON)) {
          if (message instanceof TestResultMessage) {
            results.add(((TestResultMessage) message).getResult() - MessageHelper.TEST_RESULT);
          }
        }
      } catch (Exception e) {
        throw new AssertionError(Files.readString(output), e);
      }

      Assert.assertEquals(results, expected, Files.readString(output));
    } finally {
      if (process != null) {
        process.destroyForcibly();
        process.waitFor(5, TimeUnit.SECONDS);
      }
      for (Path path : Arrays.asList(
          services, services.getParent(), services.getParent().getParent(),
          output, suite, directory)) {
        Files.deleteIfExists(path);
      }
    }
  }

  /** Creates the adapter to test. */
  protected RemoteTestNG7_9 newRemote(ITestRunnerFactory factory) {
    return new RemoteTestNG7_9() {
      @Override
      protected ITestRunnerFactory buildTestRunnerFactory() {
        return factory;
      }
    };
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
