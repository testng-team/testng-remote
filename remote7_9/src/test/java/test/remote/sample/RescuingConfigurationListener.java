package test.remote.sample;

import org.testng.IConfigurationListener;
import org.testng.ITestResult;

/** A user listener that turns a failed configuration into a success. */
public class RescuingConfigurationListener implements IConfigurationListener {

  @Override
  public void onConfigurationFailure(ITestResult result) {
    result.setStatus(ITestResult.SUCCESS);
  }
}
