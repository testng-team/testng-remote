package org.testng.compat;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.LinkedHashSet;
import java.util.Set;
import org.testng.ITestClass;
import org.testng.ITestNGListener;
import org.testng.ITestResult;

/** Shows a listener to TestNG, with the interfaces that the version in use has. */
final class ListenerBridge implements InvocationHandler {

  // The first one that exists: 6.2 to 7.13, any version since 6.2, and before 6.2.
  private static final String[] CONFIGURATION_TYPES = {
    "org.testng.IConfigurationListener2",
    "org.testng.IConfigurationListener",
    "org.testng.internal.IConfigurationListener"
  };

  /**
   * Java puts a proxy in the package of its non-public interface. So the class name of the bridges
   * starts with this package, and TestNG can recognize them by name.
   */
  interface Marker extends ITestNGListener {}

  private final ITestNGListener m_listener;

  private ListenerBridge(ITestNGListener listener) {
    m_listener = listener;
  }

  /**
   * Tells if TestNG needs a bridge to call all the methods of the listener. The other listeners must
   * not have one, because TestNG keeps only one listener of each class.
   */
  static boolean isNeededFor(ITestNGListener listener) {
    return listener instanceof ConfigurationEvents || listener instanceof ClassEvents;
  }

  static ITestNGListener create(ITestNGListener listener) {
    Set<Class<?>> types = new LinkedHashSet<>();
    types.add(Marker.class);
    addTestNGTypes(listener.getClass(), types);
    types.remove(ConfigurationEvents.class);
    types.remove(ClassEvents.class);
    if (listener instanceof ConfigurationEvents) {
      types.add(findConfigurationType());
    }
    if (listener instanceof ClassEvents) {
      Class<?> type = find("org.testng.IClassListener");
      if (type != null) {
        types.add(type);
      }
    }
    return (ITestNGListener) Proxy.newProxyInstance(
        ListenerBridge.class.getClassLoader(),
        types.toArray(new Class<?>[0]),
        new ListenerBridge(listener));
  }

  /**
   * Collects the interfaces that a proxy can have. The other ones are replaced with the interfaces
   * that they extend.
   */
  private static void addTestNGTypes(Class<?> type, Set<Class<?>> result) {
    for (Class<?> current = type; current != null; current = current.getSuperclass()) {
      for (Class<?> implemented : current.getInterfaces()) {
        if (!canBeInProxy(implemented)) {
          addTestNGTypes(implemented, result);
        } else if (ITestNGListener.class.isAssignableFrom(implemented)) {
          result.add(implemented);
        }
      }
    }
  }

  /**
   * A proxy cannot have non-public interfaces of two packages, and it has {@link Marker}. Its class
   * loader must also find each interface, but a consumer can be in a child of this class loader.
   */
  private static boolean canBeInProxy(Class<?> type) {
    return Modifier.isPublic(type.getModifiers()) && find(type.getName()) == type;
  }

  private static Class<?> findConfigurationType() {
    for (String name : CONFIGURATION_TYPES) {
      Class<?> type = find(name);
      if (type != null) {
        return type;
      }
    }
    throw new UnsupportedFeatureException("the listeners of the configuration methods");
  }

  static Class<?> find(String name) {
    try {
      return Class.forName(name, false, ListenerBridge.class.getClassLoader());
    } catch (ClassNotFoundException e) {
      return null;
    }
  }

  @Override
  public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
    if (method.getDeclaringClass() == Object.class) {
      return invokeObjectMethod(proxy, method, args);
    }
    if (method.getDeclaringClass().isInstance(m_listener)) {
      try {
        return method.invoke(m_listener, args);
      } catch (InvocationTargetException e) {
        throw e.getCause();
      }
    }
    dispatch(method.getName(), args);
    return null;
  }

  /**
   * Calls the method with the same name. All of them have one parameter. TestNG has other forms of the
   * same events, which it sends too often: for each method in 6.9.10, and twice since 7.x.
   */
  private void dispatch(String event, Object[] args) {
    if (args == null || args.length != 1) {
      return;
    }
    if (args[0] instanceof ITestClass) {
      dispatchClass(event, (ClassEvents) m_listener, (ITestClass) args[0]);
    } else if (args[0] instanceof ITestResult) {
      dispatchConfiguration(event, (ConfigurationEvents) m_listener, (ITestResult) args[0]);
    }
  }

  private static void dispatchClass(String event, ClassEvents listener, ITestClass testClass) {
    switch (event) {
      case "onBeforeClass":
        listener.onBeforeClass(testClass);
        return;
      case "onAfterClass":
        listener.onAfterClass(testClass);
        return;
      default:
        // an event of a later version
    }
  }

  private static void dispatchConfiguration(
      String event, ConfigurationEvents listener, ITestResult result) {
    switch (event) {
      case "beforeConfiguration":
        listener.beforeConfiguration(result);
        return;
      case "onConfigurationSuccess":
        listener.onConfigurationSuccess(result);
        return;
      case "onConfigurationFailure":
        listener.onConfigurationFailure(result);
        return;
      case "onConfigurationSkip":
        listener.onConfigurationSkip(result);
        return;
      default:
        // an event of a later version
    }
  }

  private Object invokeObjectMethod(Object proxy, Method method, Object[] args) {
    switch (method.getName()) {
      case "equals":
        return proxy == args[0];
      case "hashCode":
        return System.identityHashCode(proxy);
      default:
        return "bridge to " + m_listener;
    }
  }
}
