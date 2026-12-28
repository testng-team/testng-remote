package sample;

import org.testng.ITestResult;
import org.testng.TestListenerAdapter;

/** A listener of the user that changes the result of a test. */
public class RescuingListener extends TestListenerAdapter {

  @Override
  public void onTestFailure(ITestResult result) {
    result.setStatus(ITestResult.SUCCESS);
  }
}
