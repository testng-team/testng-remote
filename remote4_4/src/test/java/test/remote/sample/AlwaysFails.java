package test.remote.sample;

import org.testng.annotations.Test;

public class AlwaysFails {

  public static int invocations;

  @Test(invocationCount = 3)
  public void fails() {
    invocations++;
    throw new AssertionError();
  }
}
