package org.testng.remote.support;

import org.testng.TestNG;
import org.testng.TestNGException;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/** Reads the class names of the command line. TestNG has this code only in internal classes. */
final class ClassNames {

  private ClassNames() {}

  /**
   * Splits a value, and drops the spaces around each part. It keeps the empty parts, so that a wrong
   * value such as <code>com.acme.Selector::4</code> stays wrong.
   */
  static List<String> split(String value, String separator) {
    if (value.isEmpty()) {
      return Collections.emptyList();
    }
    return Arrays.stream(value.split(separator, -1)).map(String::trim).collect(Collectors.toList());
  }

  /** Splits a list with commas, and drops the empty parts too. */
  static List<String> splitNames(String value) {
    return split(value, ",").stream().filter(part -> !part.isEmpty()).collect(Collectors.toList());
  }

  /**
   * Returns the class, or <code>null</code> when there is none with this name.
   *
   * <p>As in TestNG, <code>-Dskip.caller.clsLoader=true</code> allows only the context class loader.
   */
  static Class<?> find(String name) {
    ClassLoader context = Thread.currentThread().getContextClassLoader();
    if (context != null) {
      try {
        return context.loadClass(name);
      } catch (ClassNotFoundException | NoClassDefFoundError e) {
        // try the class loader of TestNG
      }
    }
    if (Boolean.getBoolean("skip.caller.clsLoader")) {
      return null;
    }
    try {
      return Class.forName(name, true, TestNG.class.getClassLoader());
    } catch (ClassNotFoundException e) {
      return null;
    }
  }

  /**
   * Loads a class from its name, or from the path of its source file or class file.
   *
   * <p>The caller chooses the type. As in TestNG, a class of another type fails when TestNG creates
   * the object.
   *
   * @throws TestNGException if the class does not exist
   */
  @SuppressWarnings("unchecked")
  static <T> Class<? extends T> load(String nameOrFile) {
    Class<?> result = nameOrFile.endsWith(".class") || nameOrFile.endsWith(".java")
        ? findFile(nameOrFile)
        : find(nameOrFile.startsWith("class ") ? nameOrFile.substring(6) : nameOrFile);
    if (result == null) {
      throw new TestNGException("Cannot load class from file: " + nameOrFile);
    }
    return (Class<? extends T>) result;
  }

  // The path does not tell where the package starts: try A, then foo.A, then com.foo.A.
  private static Class<?> findFile(String file) {
    String[] segments = file.substring(0, file.lastIndexOf('.')).split("[/\\\\]");
    String name = "";
    for (int i = segments.length - 1; i >= 0; i--) {
      name = name.isEmpty() ? segments[i] : segments[i] + "." + name;
      Class<?> result = find(name);
      if (result != null) {
        return result;
      }
    }
    return null;
  }
}
