package test.remote.sample;

import org.testng.annotations.Test;

/** One success, one failure, and one method skipped because of that failure. */
public class FailedDependencySample {

  @Test
  public void passes() {}

  @Test
  public void fails() {
    throw new AssertionError("expected by the test");
  }

  @Test(dependsOnMethods = "fails")
  public void isSkipped() {}
}
