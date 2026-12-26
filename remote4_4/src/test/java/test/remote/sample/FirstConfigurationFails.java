package test.remote.sample;

import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Only the first call of the configuration method fails. */
public class FirstConfigurationFails {

  public static int configurations;
  public static int tests;

  @BeforeMethod
  public void configure() {
    configurations++;
    if (configurations == 1) {
      throw new IllegalStateException("the first one fails");
    }
  }

  @Test
  public void first() {
    tests++;
  }

  @Test
  public void second() {
    tests++;
  }
}
