package org.testng.remote.support;

import org.testng.remote.AbstractRemoteTestNGFactory;
import org.testng.remote.IRemoteTestNG;
import org.testng.shaded.osgi.framework.VersionRange;

import com.google.auto.service.AutoService;

/** Experimental: it lets testng-remote run the first versions, which nobody should use any more. */
@AutoService(RemoteTestNGFactory.class)
public class RemoteTestNGFactory2_0 extends AbstractRemoteTestNGFactory {

  private static final VersionRange RANGE = new VersionRange("[2.0,2.4)");

  @Override
  public IRemoteTestNG createRemoteTestNG() {
    return new RemoteTestNG2_0();
  }

  @Override
  protected VersionRange getAcceptableVersions() {
    return RANGE;
  }

  @Override
  public int getOrder() {
    return -1;
  }
}
