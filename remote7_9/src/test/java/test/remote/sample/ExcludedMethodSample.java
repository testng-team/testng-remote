package test.remote.sample;

import org.testng.annotations.Test;

/** Used by RemoteTestNG7_9Test. */
public class ExcludedMethodSample {

  @Test
  public void included() {}

  @Test(description = "not in this run")
  public void excluded() {}
}
