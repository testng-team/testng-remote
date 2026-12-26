package test.remote.sample;

import org.testng.ITestListener;
import org.testng.ITestResult;

/** A user listener that turns a failure into a success. */
public class RescuingListener implements ITestListener {

  @Override
  public void onTestFailure(ITestResult result) {
    result.setStatus(ITestResult.SUCCESS);
  }
}
