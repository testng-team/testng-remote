package org.testng.remote.support;

import org.testng.remote.AbstractRemoteTestNGFactory;
import org.testng.remote.IRemoteTestNG;
import org.testng.shaded.osgi.framework.VersionRange;

import com.google.auto.service.AutoService;

@AutoService(RemoteTestNGFactory.class)
public class RemoteTestNGFactory5_14_1 extends AbstractRemoteTestNGFactory {

  // Experimental. 5.14.0 has another TestRunner constructor: remote4_4 runs it by reflection.
  private static final VersionRange RANGE = new VersionRange("[5.14.1,5.14.10)");

  @Override
  public IRemoteTestNG createRemoteTestNG() {
    return new RemoteTestNG5_14_1();
  }

  @Override
  protected VersionRange getAcceptableVersions() {
    return RANGE;
  }

  @Override
  public int getOrder() {
    return 0; // below 6.0, which an unknown version takes
  }
}
