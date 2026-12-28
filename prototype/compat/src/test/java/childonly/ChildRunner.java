package childonly;

import java.util.function.Consumer;
import org.testng.ITestContext;
import org.testng.ITestResult;
import org.testng.TestNG;
import org.testng.compat.ConfigurationEvents;
import org.testng.compat.TestNGSetup;

/** A consumer in a child of the class loader that has the bridge. */
public class ChildRunner {

  private ChildRunner() {}

  public static void run(Class<?> testClass, Consumer<String> report, String outputDirectory) {
    TestNG testNG = new TestNG(false);
    testNG.setOutputDirectory(outputDirectory);
    testNG.setVerbose(0);
    testNG.setTestClasses(new Class<?>[] {testClass});
    TestNGSetup.of(testNG).addListener(new ChildListener(report));
    testNG.run();
  }

  private static class ChildListener implements ChildEvents, ConfigurationEvents {

    private final Consumer<String> m_report;

    ChildListener(Consumer<String> report) {
      m_report = report;
    }

    @Override
    public void onStart(ITestContext context) {
      m_report.accept("test started");
    }

    @Override
    public void onFinish(ITestContext context) {
      m_report.accept("test finished");
    }

    @Override
    public void onTestStart(ITestResult result) {}

    @Override
    public void onTestSuccess(ITestResult result) {}

    @Override
    public void onTestFailure(ITestResult result) {}

    @Override
    public void onTestSkipped(ITestResult result) {}

    @Override
    public void onTestFailedButWithinSuccessPercentage(ITestResult result) {}

    @Override
    public void beforeConfiguration(ITestResult result) {}

    @Override
    public void onConfigurationSuccess(ITestResult result) {
      m_report.accept("configuration passed: " + result.getMethod().getMethodName());
    }

    @Override
    public void onConfigurationFailure(ITestResult result) {}

    @Override
    public void onConfigurationSkip(ITestResult result) {}
  }
}
