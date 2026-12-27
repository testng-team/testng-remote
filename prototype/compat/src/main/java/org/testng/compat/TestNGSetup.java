package org.testng.compat;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import org.testng.ITestNGListener;
import org.testng.TestNG;

/**
 * Configures a {@link TestNG} object of any version from 6.0, where the public API of TestNG changed.
 *
 * <p>The caller creates the {@link TestNG} object, calls the stable methods directly, and runs it. So
 * this class opens no connection, prints nothing, never ends the JVM, and hides no exception. It looks
 * for methods, and never reads the version of TestNG.
 *
 * <p>Each setter throws {@link UnsupportedFeatureException} when TestNG has no such setting. The
 * caller decides if this is an error.
 *
 * <p>This is a prototype, see the README of the module.
 */
public final class TestNGSetup {

  private static final String LAST_LISTENERS = "testng.preferential.listeners.package";
  // What TestNG uses without the property.
  private static final String DEFAULT_LAST_LISTENERS = "com.intellij.rt.*";

  private final TestNG m_testNG;
  private final Set<Class<?>> m_bridgeClasses = new HashSet<>();

  private TestNGSetup(TestNG testNG) {
    m_testNG = testNG;
  }

  public static TestNGSetup of(TestNG testNG) {
    return new TestNGSetup(testNG);
  }

  /**
   * Adds a listener. Besides the interfaces of TestNG, it can implement {@link ConfigurationEvents}
   * and {@link ClassEvents}.
   *
   * <p>TestNG calls the listeners in the order of the calls. For the listeners that come from the test
   * classes, see {@link #callBridgedListenersLast()}.
   *
   * @throws IllegalStateException for a second listener with one of these two interfaces, if it has
   *     the same interfaces as the first one. TestNG would ignore one of them without a word.
   */
  public TestNGSetup addListener(ITestNGListener listener) {
    ITestNGListener added = listener;
    if (ListenerBridge.isNeededFor(listener)) {
      added = ListenerBridge.create(listener);
      if (!m_bridgeClasses.add(added.getClass())) {
        throw new IllegalStateException(
            "There is already a listener with the same interfaces as " + listener);
      }
    }
    // TestNG 9 may keep only the first one. The second one is for the versions before 6.9.13.
    if (!invokeIfPresent("addListener", ITestNGListener.class, added)) {
      require("addListener(Object)", "addListener", Object.class, added);
    }
    return this;
  }

  /**
   * Makes TestNG call the listeners with {@link ConfigurationEvents} or {@link ClassEvents} after all
   * the other ones, which can change a result. It works since TestNG 7.8, and does nothing before.
   *
   * <p>It changes a system property, because TestNG has no other way, and TestNG reads it only once.
   * So call this method before the first run in the JVM.
   */
  public static void callBridgedListenersLast() {
    String current = System.getProperty(LAST_LISTENERS, DEFAULT_LAST_LISTENERS);
    Set<String> packages = new LinkedHashSet<>();
    for (String name : current.split(",")) {
      // TestNG matches by substring, so an empty name would match every listener.
      if (!name.trim().isEmpty()) {
        packages.add(name.trim());
      }
    }
    packages.add(TestNGSetup.class.getPackage().getName() + ".*");
    System.setProperty(LAST_LISTENERS, String.join(",", packages));
  }

  public TestNGSetup setParallel(String mode) {
    Class<?> type = ListenerBridge.find("org.testng.xml.XmlSuite$ParallelMode");
    if (type == null || !invokeIfPresent("setParallel", type, valid(type, "getValidParallel", mode))) {
      require("a parallel mode", "setParallel", String.class, mode);
    }
    return this;
  }

  public TestNGSetup setConfigFailurePolicy(String policy) {
    Class<?> type = ListenerBridge.find("org.testng.xml.XmlSuite$FailurePolicy");
    if (type == null
        || !invokeIfPresent("setConfigFailurePolicy", type, valid(type, "getValidPolicy", policy))) {
      require(
          "a policy for the configuration failures", "setConfigFailurePolicy", String.class, policy);
    }
    return this;
  }

  public TestNGSetup setPreserveOrder(boolean value) {
    return require("preserving the order", "setPreserveOrder", boolean.class, value);
  }

  public TestNGSetup setGroupByInstances(boolean value) {
    return require("grouping by instances", "setGroupByInstances", boolean.class, value);
  }

  public TestNGSetup setSuiteThreadPoolSize(int size) {
    return require("a thread pool for the suites", "setSuiteThreadPoolSize", Integer.class, size);
  }

  /**
   * Sets the class that creates the thread pools: an <code>IExecutorServiceFactory</code> since TestNG
   * 7.10, and an <code>IExecutorFactory</code> from 7.0 to 7.9.
   */
  public TestNGSetup setThreadPoolFactory(Class<?> factory) {
    Class<?> type = ListenerBridge.find("org.testng.IExecutorServiceFactory");
    if (type == null) {
      return require(
          "a thread pool factory", "setExecutorFactoryClass", String.class, factory.getName());
    }
    if (!type.isAssignableFrom(factory)) {
      throw new IllegalArgumentException(factory.getName() + " does not implement " + type.getName());
    }
    Object instance;
    try {
      instance = factory.getConstructor().newInstance();
    } catch (InvocationTargetException e) {
      throw rethrow(e);
    } catch (ReflectiveOperationException e) {
      throw new IllegalArgumentException("Cannot create " + factory.getName(), e);
    }
    return require("a thread pool factory", "setExecutorServiceFactory", type, instance);
  }

  /** Converts a value as TestNG does, but refuses the wrong ones, which TestNG makes null. */
  private static Object valid(Class<?> type, String converter, String value) {
    Object result;
    try {
      result = type.getMethod(converter, String.class).invoke(null, value);
    } catch (NoSuchMethodException e) {
      return null;
    } catch (InvocationTargetException e) {
      throw rethrow(e);
    } catch (IllegalAccessException e) {
      throw new IllegalStateException(e);
    }
    if (result == null) {
      throw new IllegalArgumentException("Not a valid " + type.getSimpleName() + ": " + value);
    }
    return result;
  }

  private TestNGSetup require(String feature, String method, Class<?> type, Object value) {
    if (!invokeIfPresent(method, type, value)) {
      throw new UnsupportedFeatureException(feature);
    }
    return this;
  }

  private boolean invokeIfPresent(String name, Class<?> type, Object value) {
    Method method;
    try {
      method = TestNG.class.getMethod(name, type);
    } catch (NoSuchMethodException e) {
      return false;
    }
    try {
      method.invoke(m_testNG, value);
      return true;
    } catch (InvocationTargetException e) {
      throw rethrow(e);
    } catch (IllegalAccessException e) {
      throw new IllegalStateException(e);
    }
  }

  private static RuntimeException rethrow(InvocationTargetException e) {
    if (e.getCause() instanceof Error) {
      throw (Error) e.getCause();
    }
    return e.getCause() instanceof RuntimeException
        ? (RuntimeException) e.getCause()
        : new IllegalStateException(e.getCause());
  }
}
