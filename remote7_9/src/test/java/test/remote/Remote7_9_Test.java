package test.remote;

import org.testng.internal.Version;

public class Remote7_9_Test extends RemoteTest {

  @Override
  protected String getTestNGVersion() {
    // TestNG 7.4-7.8 reaches this adapter only when detection finds no version.
    return System.getProperty("testng.routed.here") == null ? Version.VERSION : "7.9.0";
  }

}
