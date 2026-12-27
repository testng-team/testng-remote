package nativerunner;

import java.util.Arrays;
import java.util.function.Consumer;
import org.testng.ISuite;
import org.testng.ISuiteListener;
import org.testng.ITestClass;
import org.testng.ITestContext;
import org.testng.ITestListener;
import org.testng.ITestResult;
import org.testng.compat.ClassEvents;
import org.testng.compat.ConfigurationEvents;

/** Stands for the listener of a build tool, which sends the events with its own transport. */
class ReportingListener
    implements ISuiteListener, ITestListener, ConfigurationEvents, ClassEvents {

  private final Consumer<String> m_report;

  ReportingListener(Consumer<String> report) {
    m_report = report;
  }

  @Override
  public void onStart(ISuite suite) {
    m_report.accept("suite started: " + suite.getName());
  }

  @Override
  public void onFinish(ISuite suite) {
    m_report.accept("suite finished: " + suite.getName());
  }

  @Override
  public void onStart(ITestContext context) {
    m_report.accept("test started: " + context.getName());
  }

  @Override
  public void onFinish(ITestContext context) {
    m_report.accept("test finished: " + context.getName());
  }

  @Override
  public void onBeforeClass(ITestClass testClass) {
    m_report.accept("class started: " + testClass.getName());
  }

  @Override
  public void onAfterClass(ITestClass testClass) {
    m_report.accept("class finished: " + testClass.getName());
  }

  @Override
  public void onTestStart(ITestResult result) {
    report("method started", result);
  }

  @Override
  public void onTestSuccess(ITestResult result) {
    // The status, because a listener of the user can change it.
    report(result.getStatus() == ITestResult.SUCCESS ? "passed" : "not passed", result);
  }

  @Override
  public void onTestFailure(ITestResult result) {
    report(result.getStatus() == ITestResult.FAILURE ? "failed" : "rescued", result);
  }

  @Override
  public void onTestSkipped(ITestResult result) {
    report("skipped", result);
  }

  @Override
  public void onTestFailedButWithinSuccessPercentage(ITestResult result) {
    report("tolerated", result);
  }

  @Override
  public void beforeConfiguration(ITestResult result) {
    report("configuration started", result);
  }

  @Override
  public void onConfigurationSuccess(ITestResult result) {
    report("configuration passed", result);
  }

  @Override
  public void onConfigurationFailure(ITestResult result) {
    report("configuration failed", result);
  }

  @Override
  public void onConfigurationSkip(ITestResult result) {
    report("configuration skipped", result);
  }

  private void report(String event, ITestResult result) {
    Object[] parameters = result.getMethod().isTest() ? result.getParameters() : new Object[0];
    m_report.accept(event + ": " + result.getMethod().getMethodName()
        + (parameters.length == 0 ? "" : Arrays.toString(parameters)));
  }
}
