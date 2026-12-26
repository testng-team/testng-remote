package org.testng.remote.support;

import org.testng.remote.AbstractRemoteTestNGFactory;
import org.testng.remote.IRemoteTestNG;
import org.testng.shaded.osgi.framework.VersionRange;

import com.google.auto.service.AutoService;

/** Experimental: it lets testng-remote run very old versions, which nobody should use any more. */
@AutoService(RemoteTestNGFactory.class)
public class RemoteTestNGFactory4_4 extends AbstractRemoteTestNGFactory {

  private static final VersionRange RANGE = new VersionRange("[4.4.7,5.14.1)");

  @Override
  public IRemoteTestNG createRemoteTestNG() {
    return new RemoteTestNG4_4();
  }

  @Override
  protected VersionRange getAcceptableVersions() {
    return RANGE;
  }

  @Override
  public int getOrder() {
    return 0;
  }
}
