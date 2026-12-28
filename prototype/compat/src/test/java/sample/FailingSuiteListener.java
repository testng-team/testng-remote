package sample;

import org.testng.ISuite;
import org.testng.ISuiteListener;

/** A listener of the user that stops the run. */
public class FailingSuiteListener implements ISuiteListener {

  @Override
  public void onStart(ISuite suite) {
    throw new IllegalStateException("from the listener");
  }

  @Override
  public void onFinish(ISuite suite) {}
}
