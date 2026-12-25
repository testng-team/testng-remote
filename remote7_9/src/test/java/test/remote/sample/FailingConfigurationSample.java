package test.remote.sample;

import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

/** Used by RemoteTestNG7_9Test. */
public class FailingConfigurationSample {

  @BeforeClass
  public void setUp() {
    throw new IllegalStateException("expected by the test");
  }

  @Test
  public void isSkipped() {}
}
