package org.testng.remote.support;

import org.testng.IConfigurationListener;
import org.testng.ITestContext;
import org.testng.ITestListener;
import org.testng.ITestResult;
import org.testng.remote.strprotocol.MessageHub;
import org.testng.remote.strprotocol.TestMessage;
import org.testng.remote.strprotocol.TestResultMessage;

/**
 * Sends the events of every <code>&lt;test&gt;</code> to the client.
 *
 * <p>One instance serves the whole run, and tests can run in parallel. So this class keeps no state:
 * it reads the suite and the test from the context of each event.
 */
class RemoteTestListener7_9 implements ITestListener, IConfigurationListener {
  private final MessageHub m_sender;

  RemoteTestListener7_9(MessageHub sender) {
    m_sender = sender;
  }

  @Override
  public void onStart(ITestContext context) {
    m_sender.sendMessage(new TestMessage(context, true /*start*/));
  }

  @Override
  public void onFinish(ITestContext context) {
    m_sender.sendMessage(new TestMessage(context, false /*end*/));
  }

  @Override
  public void onTestStart(ITestResult result) {
    send(result);
  }

  @Override
  public void onTestSuccess(ITestResult result) {
    send(result);
  }

  @Override
  public void onTestFailure(ITestResult result) {
    send(result);
  }

  @Override
  public void onTestFailedButWithinSuccessPercentage(ITestResult result) {
    send(result);
  }

  @Override
  public void onTestSkipped(ITestResult result) {
    send(result);
  }

  // The client shows the configuration methods that fail or are skipped in its main view.
  @Override
  public void onConfigurationFailure(ITestResult result) {
    send(result);
  }

  @Override
  public void onConfigurationSkip(ITestResult result) {
    send(result);
  }

  private void send(ITestResult result) {
    m_sender.sendMessage(new TestResultMessage(result.getTestContext(), result));
  }
}
