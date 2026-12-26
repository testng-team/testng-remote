package org.testng.remote;

import org.testng.TestNGException;

/**
 * Creates a {@link TestNGException}, for the classes that must also load with TestNG 2.0 and 2.1.
 *
 * <p>These versions have no package <code>org.testng</code>. The JVM loads the type of an exception as
 * soon as it links a class that throws or catches it, so only {@link Factory} may name this one.
 */
public final class TestNGErrors {

  private TestNGErrors() {}

  public static RuntimeException create(String message) {
    return create(message, null);
  }

  public static RuntimeException create(String message, Throwable cause) {
    try {
      return Factory.create(message, cause);
    } catch (NoClassDefFoundError e) {
      return new IllegalStateException(message, cause);
    }
  }

  private static class Factory {
    static RuntimeException create(String message, Throwable cause) {
      return cause == null ? new TestNGException(message) : new TestNGException(message, cause);
    }
  }
}
