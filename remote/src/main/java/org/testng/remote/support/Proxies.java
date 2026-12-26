package org.testng.remote.support;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/** Implements the interfaces of TestNG that are not the same in all versions. */
final class Proxies {

  private Proxies() {}

  /**
   * Implements an interface. Two proxies are equal only if they are the same object, as for a class
   * without <code>equals</code>. The handler does not get the methods of {@link Object}.
   */
  static <T> T implement(Class<T> type, InvocationHandler handler) {
    Object result = Proxy.newProxyInstance(
        Proxies.class.getClassLoader(),
        new Class<?>[] {type},
        (proxy, method, args) ->
            method.getDeclaringClass() == Object.class
                ? invokeObjectMethod(type, proxy, method, args)
                : handler.invoke(proxy, method, args));
    return type.cast(result);
  }

  private static Object invokeObjectMethod(
      Class<?> type, Object proxy, Method method, Object[] args) {
    switch (method.getName()) {
      case "equals":
        return proxy == args[0];
      case "hashCode":
        return System.identityHashCode(proxy);
      case "toString":
        return "testng-remote " + type.getSimpleName() + "@"
            + Integer.toHexString(System.identityHashCode(proxy));
      default:
        // a proxy gets no other method of Object
        throw new UnsupportedOperationException(method.toString());
    }
  }
}
