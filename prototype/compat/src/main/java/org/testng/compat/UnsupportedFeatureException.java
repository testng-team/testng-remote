package org.testng.compat;

/** The TestNG version in use does not have the requested feature. The run is not changed. */
public class UnsupportedFeatureException extends RuntimeException {

  private static final long serialVersionUID = 1;

  UnsupportedFeatureException(String feature) {
    super("This version of TestNG does not support " + feature);
  }
}
