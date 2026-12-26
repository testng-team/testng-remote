package test.remote.sample;

import org.testng.annotations.Listeners;
import org.testng.annotations.Test;

/** Like RescuedFailureSample, with the listener in an annotation. Used by RemoteTestNG7_9Test. */
@Listeners(RescuingListener.class)
public class AnnotatedRescuedFailureSample {

  @Test
  public void fails() {
    throw new AssertionError("expected by the test");
  }
}
