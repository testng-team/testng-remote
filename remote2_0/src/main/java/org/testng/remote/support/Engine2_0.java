package org.testng.remote.support;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/** Calls the TestNG that is in the package <code>com.beust.testng</code>. */
final class Engine2_0 {

  private static final String PACKAGE = "com.beust.testng.";

  private Engine2_0() {}

  static Class<?> type(String name) throws ClassNotFoundException {
    return Class.forName(PACKAGE + name);
  }

  static boolean hasType(String name) {
    try {
      type(name);
      return true;
    } catch (ClassNotFoundException e) {
      return false;
    }
  }

  /**
   * Calls a method without parameters.
   *
   * @param type a public type that has the method: the class of the target may be hidden
   */
  static Object get(String type, Object target, String method) throws Exception {
    return invoke(target, type(type).getMethod(method));
  }

  static Object invoke(Object target, Method method, Object... args)
      throws Exception {
    try {
      return method.invoke(target, args);
    } catch (InvocationTargetException e) {
      throw unwrap(e);
    }
  }

  static Object newInstance(Constructor<?> constructor) throws Exception {
    try {
      return constructor.newInstance();
    } catch (InvocationTargetException e) {
      throw unwrap(e);
    }
  }

  /** Throws the cause if it is an error, else returns it. */
  private static Exception unwrap(InvocationTargetException e) {
    if (e.getCause() instanceof Error) {
      throw (Error) e.getCause();
    }
    return (Exception) e.getCause();
  }

  static Object implement(String type, InvocationHandler handler) throws ClassNotFoundException {
    return Proxies.implement(type(type), handler);
  }
}
