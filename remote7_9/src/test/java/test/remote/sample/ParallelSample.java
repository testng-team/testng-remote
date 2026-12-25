package test.remote.sample;

import org.testng.annotations.Test;

/** Used by RemoteTestNG7_9Test. */
public class ParallelSample {
  public static final int INVOCATIONS = 250;

  @Test(invocationCount = INVOCATIONS, threadPoolSize = 4)
  public void passes() {}
}
