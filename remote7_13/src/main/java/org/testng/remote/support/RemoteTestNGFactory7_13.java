package org.testng.remote.support;

import org.testng.TestNG;
import org.testng.remote.AbstractRemoteTestNGFactory;
import org.testng.remote.IRemoteTestNG;
import org.testng.shaded.osgi.framework.Version;
import org.testng.shaded.osgi.framework.VersionRange;

import com.google.auto.service.AutoService;

import java.util.List;

@AutoService(RemoteTestNGFactory.class)
public class RemoteTestNGFactory7_13 extends AbstractRemoteTestNGFactory {

  private static final VersionRange RANGE = new VersionRange("7.13");

  /**
   * An unreleased build can have no version. This adapter has the highest order, so it would get all
   * of them. It accepts only those with the methods it calls, and leaves the older ones to the
   * adapter for 7.9.
   */
  @Override
  public boolean accept(Version version) {
    return version == null ? hasTheSettersOfTestNG7_13() : super.accept(version);
  }

  private static boolean hasTheSettersOfTestNG7_13() {
    try {
      TestNG.class.getMethod("setCommandLineMethods", List.class);
      return true;
    } catch (NoSuchMethodException | LinkageError e) {
      return false;
    }
  }

  @Override
  public IRemoteTestNG createRemoteTestNG() {
    return new RemoteTestNG7_13();
  }

  @Override
  protected VersionRange getAcceptableVersions() {
    return RANGE;
  }

  @Override
  public int getOrder() {
    return 9;
  }
}
