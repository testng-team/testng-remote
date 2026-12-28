package sample;

import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/** One method for each result. It uses only what TestNG 6.0 has. */
public class Lifecycle {

  @BeforeClass
  public void beforeClass() {}

  @AfterMethod
  public void afterMethod() {}

  @Test(groups = "included")
  public void passes() {}

  @Test(groups = "included")
  public void fails() {
    throw new IllegalStateException("expected");
  }

  @Test(groups = "included", dependsOnMethods = "fails")
  public void isSkipped() {}

  @DataProvider
  public Object[][] rows() {
    return new Object[][] {{"a"}, {"b"}};
  }

  @Test(groups = "included", dataProvider = "rows")
  public void hasRows(String row) {}

  @Test(groups = {"included", "excluded"})
  public void isExcluded() {}
}
