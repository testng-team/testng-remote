package org.testng.remote.support;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;

import org.testng.remote.strprotocol.MessageHelper;
import org.testng.remote.strprotocol.MessageHub;
import org.testng.remote.strprotocol.TestMessage;
import org.testng.remote.strprotocol.TestResultMessage;

/**
 * Sends the results of one test. It implements the <code>ITestListener</code> of TestNG 2.0 and 2.1,
 * which does not tell when a method starts.
 */
class RemoteTestListener2_0 implements InvocationHandler {

  /** 2.1 renamed it. */
  private static final String METHOD_TYPE =
      Engine2_0.hasType("ITestNGMethod") ? "ITestNGMethod" : "ITestMethod";

  private final String m_suiteName;
  private final String m_testName;
  private final MessageHub m_hub;

  private final AtomicInteger m_passed = new AtomicInteger();
  private final AtomicInteger m_failed = new AtomicInteger();
  private final AtomicInteger m_skipped = new AtomicInteger();
  private final AtomicInteger m_failedWithinPercentage = new AtomicInteger();

  RemoteTestListener2_0(String suiteName, String testName, MessageHub hub) {
    m_suiteName = suiteName;
    m_testName = testName;
    m_hub = hub;
  }

  /** Calls a method of <code>ITestMethod</code>, or <code>ITestNGMethod</code> since 2.1. */
  static Object ofMethod(Object testMethod, String method) throws Exception {
    return Engine2_0.get(METHOD_TYPE, testMethod, method);
  }

  @Override
  public Object invoke(Object proxy, Method method, Object[] args) throws Exception {
    switch (method.getName()) {
      case "onStart":
        sendTest(args[0], true);
        break;
      case "onFinish":
        sendTest(args[0], false);
        break;
      case "onTestSuccess":
        sendResult(args[0], MessageHelper.PASSED_TEST, m_passed);
        break;
      case "onTestFailure":
        sendResult(args[0], MessageHelper.FAILED_TEST, m_failed);
        break;
      case "onTestSkipped":
        sendResult(args[0], MessageHelper.SKIPPED_TEST, m_skipped);
        break;
      case "onTestFailedButWithinSuccessPercentage":
        sendResult(
            args[0], MessageHelper.FAILED_ON_PERCENTAGE_TEST, m_failedWithinPercentage);
        break;
      default:
        throw new UnsupportedOperationException(method.toString());
    }
    return null;
  }

  private void sendTest(Object context, boolean isStart) throws Exception {
    Object[] methods = (Object[]) Engine2_0.get("ITestContext", context, "getAllTestMethods");
    m_hub.sendMessage(new TestMessage(isStart, m_suiteName, m_testName, methods.length,
        m_passed.get(), m_failed.get(), m_skipped.get(), m_failedWithinPercentage.get()));
  }

  private void sendResult(Object result, int status, AtomicInteger counter) throws Exception {
    boolean isRenamed = METHOD_TYPE.equals("ITestNGMethod");
    Object testMethod = ofResult(result, isRenamed ? "getMethod" : "getTestMethod");
    // TestNG also calls this listener for the configuration methods.
    if ((boolean) ofMethod(testMethod, "isTest")) {
      counter.incrementAndGet();
    }

    Object testClass = ofResult(result, "getTestClass");
    String className = (String) Engine2_0.get("IClass", testClass, "getName");
    String methodName = ((Method) ofMethod(testMethod, "getMethod")).getName();
    // 2.0 has no such option: it runs each method once.
    int invocationCount = isRenamed ? (int) ofMethod(testMethod, "getInvocationCount") : 1;
    m_hub.sendMessage(new TestResultMessage(status, m_suiteName, m_testName, className, methodName,
        methodName, className, new String[0], (long) ofResult(result, "getStartMillis"),
        (long) ofResult(result, "getEndMillis"),
        getStackTrace((Throwable) ofResult(result, "getThrowable")), invocationCount, 0));
  }

  private static Object ofResult(Object result, String method) throws Exception {
    return Engine2_0.get("ITestResult", result, method);
  }

  private static String getStackTrace(Throwable throwable) {
    if (throwable == null) {
      return null;
    }
    StringWriter result = new StringWriter();
    throwable.printStackTrace(new PrintWriter(result, true));
    return MessageHelper.replaceUnicodeCharactersWithAscii(result.toString());
  }
}
