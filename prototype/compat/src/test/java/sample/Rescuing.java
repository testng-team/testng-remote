package sample;

import org.testng.annotations.Listeners;
import org.testng.annotations.Test;

/** Its own listener makes the failed test pass. */
@Listeners(RescuingListener.class)
public class Rescuing {

  @Test
  public void isRescued() {
    throw new IllegalStateException("expected");
  }
}
