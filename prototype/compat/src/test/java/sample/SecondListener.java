package sample;

import org.testng.ITestContext;
import org.testng.TestListenerAdapter;

/** A listener of the user with the same interfaces as another one. */
public class SecondListener extends TestListenerAdapter {

  @Override
  public void onStart(ITestContext context) {
    System.setProperty("sample.SecondListener", "called");
  }
}
