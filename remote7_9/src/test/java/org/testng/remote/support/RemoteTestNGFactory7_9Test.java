package org.testng.remote.support;

import org.testng.Assert;
import org.testng.annotations.Test;

public class RemoteTestNGFactory7_9Test {

  @Test
  public void winsWhenTheVersionIsUnknown() {
    // RemoteTestNGFactory7_8 has order 7, and every factory accepts a null version.
    Assert.assertTrue(new RemoteTestNGFactory7_9().getOrder() > 7);
  }
}
