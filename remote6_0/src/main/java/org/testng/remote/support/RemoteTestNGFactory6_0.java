package org.testng.remote.support;

import org.testng.remote.AbstractRemoteTestNGFactory;
import org.testng.remote.IRemoteTestNG;
import org.testng.shaded.osgi.framework.VersionRange;

import com.google.auto.service.AutoService;

@AutoService(RemoteTestNGFactory.class)
public class RemoteTestNGFactory6_0 extends AbstractRemoteTestNGFactory {

  // 5.14.1 to 5.14.10 are experimental. 5.14.0 has another TestRunner constructor: remote4_4 runs it by reflection.
  private static final VersionRange RANGE = new VersionRange("[5.14.1,6.5.1)");

  @Override
  public IRemoteTestNG createRemoteTestNG() {
    return new RemoteTestNG6_0();
  }

  @Override
  protected VersionRange getAcceptableVersions() {
    return RANGE;
  }

  @Override
  public int getOrder() {
    return 1;
  }
}
