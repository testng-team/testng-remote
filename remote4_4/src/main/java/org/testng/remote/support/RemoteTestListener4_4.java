package org.testng.remote.support;

import java.util.concurrent.atomic.AtomicInteger;

import org.testng.ISuite;
import org.testng.ITestContext;
import org.testng.ITestListener;
import org.testng.ITestResult;
import org.testng.remote.strprotocol.MessageHub;
import org.testng.remote.strprotocol.TestMessage;
import org.testng.remote.strprotocol.TestResultMessage;
import org.testng.xml.XmlTest;

/** Sends the results of one <code>TestRunner</code>. */
class RemoteTestListener4_4 implements ITestListener {

  private final String m_suiteName;
  private final String m_testName;
  private final MessageHub m_hub;

  // The type of ITestContext#getPassedTests() is not the same in all versions.
  private final AtomicInteger m_passed = new AtomicInteger();
  private final AtomicInteger m_failed = new AtomicInteger();
  private final AtomicInteger m_skipped = new AtomicInteger();
  private final AtomicInteger m_failedWithinPercentage = new AtomicInteger();

  RemoteTestListener4_4(ISuite suite, XmlTest test, MessageHub hub) {
    m_suiteName = suite.getName();
    m_testName = test.getName();
    m_hub = hub;
  }

  @Override
  public void onStart(ITestContext context) {
    send(context, true);
  }

  @Override
  public void onFinish(ITestContext context) {
    send(context, false);
  }

  @Override
  public void onTestStart(ITestResult result) {
    send(result);
  }

  @Override
  public void onTestSuccess(ITestResult result) {
    count(m_passed, result);
    send(result);
  }

  @Override
  public void onTestFailure(ITestResult result) {
    count(m_failed, result);
    send(result);
  }

  @Override
  public void onTestSkipped(ITestResult result) {
    count(m_skipped, result);
    send(result);
  }

  @Override
  public void onTestFailedButWithinSuccessPercentage(ITestResult result) {
    count(m_failedWithinPercentage, result);
    send(result);
  }

  /** Before 5.5, TestNG also calls this listener for the configuration methods. */
  private static void count(AtomicInteger counter, ITestResult result) {
    if (result.getMethod().isTest()) {
      counter.incrementAndGet();
    }
  }

  final void send(ITestResult result) {
    m_hub.sendMessage(new TestResultMessage(m_suiteName, m_testName, result));
  }

  private void send(ITestContext context, boolean isStart) {
    m_hub.sendMessage(new TestMessage(isStart, m_suiteName, m_testName,
        context.getAllTestMethods().length, m_passed.get(), m_failed.get(), m_skipped.get(),
        m_failedWithinPercentage.get()));
  }
}
