package org.testng.remote.support;

import org.testng.Assert;
import org.testng.annotations.Test;
import org.testng.shaded.osgi.framework.Version;

public class RemoteTestNGFactory7_13Test {

  // The build also runs this test with a TestNG version that this adapter does not support.
  @Test
  public void aBuildOfUnknownVersionGetsAnAdapterThatWorks() {
    String expected = "RemoteTestNGFactory" + System.getProperty("expected.adapter", "7_13");

    Assert.assertEquals(ServiceLoaderHelper.getFirst(null).getClass().getSimpleName(), expected);
    Assert.assertEquals(
        ServiceLoaderHelper.getFirstQuietly((Version) null)
            .getClass().getSimpleName(),
        expected);
  }

  @Test
  public void theRangesDoNotOverlap() {
    Assert.assertEquals(ServiceLoaderHelper.getFirstQuietly("7.12.0").getClass(),
        RemoteTestNGFactory7_9.class);
    Assert.assertEquals(ServiceLoaderHelper.getFirstQuietly("7.13.0").getClass(),
        RemoteTestNGFactory7_13.class);
    Assert.assertEquals(ServiceLoaderHelper.getFirstQuietly("9.0.0").getClass(),
        RemoteTestNGFactory7_13.class);
  }
}
