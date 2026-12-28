package sample;

import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

public class FailingConfiguration {

  @BeforeClass(alwaysRun = true)
  public void failingConfiguration() {
    throw new IllegalStateException("expected");
  }

  @BeforeMethod(alwaysRun = true)
  public void skippedConfiguration() {}

  @Test(groups = "included")
  public void skippedTest() {}
}
