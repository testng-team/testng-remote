package org.testng.compat;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Changes the order of the listeners for the whole JVM.
 *
 * <p>This is not in {@link TestNGSetup}, because it is not a setting of one <code>TestNG</code>
 * object. TestNG has only a system property for it, which it reads once, before its first run. So:
 *
 * <ul>
 *   <li>Only the launcher that owns the JVM may use this class, when it starts, before it creates a
 *       <code>TestNG</code> object. Later, the call can do nothing.
 *   <li>It acts on every <code>TestNG</code> object in the JVM. So it also changes the order for
 *       another runner that uses this library, unless that runner relocated it.
 *   <li>Nothing can restore the order after the first run.
 * </ul>
 */
public final class JvmListenerOrder {

  static final String PROPERTY = "testng.preferential.listeners.package";
  // What TestNG uses without the property.
  private static final String DEFAULT = "com.intellij.rt.*";

  private JvmListenerOrder() {}

  /**
   * Makes TestNG call the listeners with {@link ConfigurationEvents} or {@link ClassEvents} after all
   * the other ones, which can change a result. It works since TestNG 7.8, and does nothing before.
   *
   * <p>It keeps the packages that the property already has.
   */
  public static void callBridgedListenersLast() {
    System.setProperty(PROPERTY, addThisPackage(System.getProperty(PROPERTY, DEFAULT)));
  }

  static String addThisPackage(String current) {
    Set<String> packages = new LinkedHashSet<>();
    for (String name : current.split(",")) {
      // TestNG matches by substring, so an empty name would match every listener.
      if (!name.trim().isEmpty()) {
        packages.add(name.trim());
      }
    }
    packages.add(JvmListenerOrder.class.getPackage().getName() + ".*");
    return String.join(",", packages);
  }
}
