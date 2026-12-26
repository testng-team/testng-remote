package test.remote.sample;

import org.testng.annotations.Test;

/** Fails, so that RescuingListener can change the result. Used by RemoteTestNG7_9Test. */
public class RescuedFailureSample {

  @Test
  public void fails() {
    throw new AssertionError("expected by the test");
  }
}
