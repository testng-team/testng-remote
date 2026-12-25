package org.testng.remote.support;

import org.testng.Assert;
import org.testng.ITestResult;
import org.testng.ITestRunnerFactory;
import org.testng.annotations.Test;
import org.testng.remote.strprotocol.IMessage;
import org.testng.remote.strprotocol.JsonMessageSender;
import org.testng.remote.strprotocol.MessageHelper;
import org.testng.remote.strprotocol.MessageHub;
import org.testng.remote.strprotocol.TestMessage;
import org.testng.remote.strprotocol.TestResultMessage;
import org.testng.xml.XmlClass;
import org.testng.xml.XmlSuite;
import org.testng.xml.XmlTest;

import test.remote.sample.FailingConfigurationSample;
import test.remote.sample.PassingSample;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class RemoteTestNG7_9Test {

  @Test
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

  @Test
  public void parallelTestsDoNotMixTheirResults() throws Exception {
    List<String> sequential = run(new RemoteTestNG7_9(), XmlSuite.ParallelMode.NONE);
    List<String> parallel = run(new RemoteTestNG7_9(), XmlSuite.ParallelMode.TESTS);

    Assert.assertEquals(sequential.size(), 9);
    Collections.sort(sequential);
    Collections.sort(parallel);
    Assert.assertEquals(parallel, sequential);
  }

  @Test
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

  private static List<String> run(RemoteTestNG7_9 remote, XmlSuite.ParallelMode parallel)
      throws Exception {
    // A new port for each run: the server socket of the previous run can still be closing.
    int port = findFreePort();
    remote.setXmlSuites(Collections.singletonList(createSuite(parallel)));
    remote.setUseDefaultListeners(false);
    remote.dontExit(true);
    remote.setHost("localhost");
    remote.setSerPort(port);
    remote.setProtocol("json");
    Thread thread = new Thread(remote::run);
    thread.start();

    MessageHub hub = new MessageHub(new JsonMessageSender("localhost", port));
    List<String> events = new ArrayList<>();
    hub.initReceiver();
    IMessage message = hub.receiveMessage();
    while (message != null) {
      if (message instanceof TestMessage) {
        TestMessage test = (TestMessage) message;
        events.add(test.getTestName() + (test.isMessageOnStart() ? " started" : " finished"));
      } else if (message instanceof TestResultMessage) {
        TestResultMessage result = (TestResultMessage) message;
        events.add(result.getName() + " " + result.getMethod() + " "
            + (result.getResult() - MessageHelper.TEST_RESULT));
      }
      message = hub.receiveMessage();
    }
    hub.shutDown();
    thread.join();
    return events;
  }

  private static int findFreePort() throws IOException {
    try (ServerSocket socket = new ServerSocket(0)) {
      return socket.getLocalPort();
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
