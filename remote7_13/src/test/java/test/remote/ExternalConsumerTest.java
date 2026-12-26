package test.remote;

import org.testng.Assert;
import org.testng.TestNGException;
import org.testng.annotations.Test;
import org.testng.remote.IRemoteTestNG;
import org.testng.remote.TestNGArgs;
import org.testng.remote.support.RemoteTestNG7_13;

/** Uses only the public API, from another package than testng-remote. */
public class ExternalConsumerTest {

  @Test
  public void configuresAnAdapterFromACommandLine() {
    RemoteTestNG7_13 remote = new RemoteTestNG7_13();

    ((IRemoteTestNG) remote).configure(
        TestNGArgs.parse("-d", "some/output", "-suitethreadpoolsize", "3", "suite.xml"));

    Assert.assertEquals(remote.getOutputDirectory(), "some/output");
    Assert.assertEquals(remote.getSuiteThreadPoolSize(), Integer.valueOf(3));
  }

  @Test
  public void tellsWhichOptionsAreGiven() {
    TestNGArgs args = TestNGArgs.parse("-groups", "fast", "suite.xml");

    Assert.assertTrue(args.isGiven("-groups"));
    Assert.assertFalse(args.isGiven("-excludegroups"));
  }

  @Test(expectedExceptions = TestNGException.class)
  public void refusesAnOptionWithoutItsValue() {
    TestNGArgs.parse("-groups");
  }
}
