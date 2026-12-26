package org.testng.remote.support;

import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;

import org.testng.remote.RemoteTestNG;
import org.testng.remote.TestNGErrors;
import org.testng.shaded.osgi.framework.Version;

public final class ServiceLoaderHelper {

    private ServiceLoaderHelper() {}

    public static RemoteTestNGFactory getFirst(Version version) {
        List<RemoteTestNGFactory> factories = new ArrayList<>();
        for (RemoteTestNGFactory factory : ServiceLoader.load(RemoteTestNGFactory.class)) {
            if (factory.accept(version)) {
                factories.add(factory);
            }
        }
        if (factories.isEmpty()) {
            throw TestNGErrors.create(version + " is not a supported TestNG version");
        }
        if (factories.size() > 1) {
            System.err.println("[ServiceLoaderHelper] More than one working implementation for '" + version + "', we will use the first one");
        }

        Collections.sort(factories, new Comparator<RemoteTestNGFactory>() {
          @Override
          public int compare(RemoteTestNGFactory o1, RemoteTestNGFactory o2) {
            // the newest first
            return o2.getOrder() - o1.getOrder();
          }
        });

        return factories.get(0);
    }

  public static RemoteTestNGFactory getFirstQuietly(String version) {
    return getFirstQuietly(Version.parseVersion(version));
  }

  /**
   * Get the RemoteTestNGFactory with the highest order on classpath.
   * <p>
   * Unlike {@link #getFirst(Version)}, it reads the services files itself and
   * skips broken entries.
   * </p>
   * @param version
   * @return
   * @throws org.testng.TestNGException if not found
   */
  public static RemoteTestNGFactory getFirstQuietly(Version version) {
    ClassLoader cl = RemoteTestNGFactory.class.getClassLoader();
    List<String> names = new ArrayList<>();
    Throwable failure = null;
    try {
      for (URL url : Collections.list(
          cl.getResources("META-INF/services/" + RemoteTestNGFactory.class.getName()))) {
        try (BufferedReader r = new BufferedReader(
            new InputStreamReader(url.openStream(), StandardCharsets.UTF_8))) {
          int lc = 1;
          while ((lc = parseLine(RemoteTestNGFactory.class, url, r, lc, names)) >= 0) {
            // noop
          }
        } catch (IOException | ServiceConfigurationError ex) {
          report("using the entries read before the error in " + url, ex);
          failure = ex;
        }
      }
    } catch (IOException ex) {
      report("cannot list the services files", ex);
      failure = ex;
    }

    RemoteTestNGFactory best = null;
    int bestOrder = 0;
    for (String name : names) {
      try {
        // Check the type first, so no other class gets constructed.
        RemoteTestNGFactory factory = Class.forName(name, false, cl)
            .asSubclass(RemoteTestNGFactory.class)
            .newInstance();
        if (factory.accept(version)) {
          int order = factory.getOrder();
          if (best == null || order > bestOrder) {
            best = factory;
            bestOrder = order;
          }
        }
      } catch (Exception | LinkageError | ServiceConfigurationError | AssertionError ex) {
        report("skipping " + name, ex);
        failure = ex;
      }
    }

    if (best == null) {
      if (failure != null) {
        throw TestNGErrors.create("No loadable adapter accepts TestNG version " + version
            + "; at least one failed to load", failure);
      }
      throw TestNGErrors.create(version + " is not a supported TestNG version");
    }
    return best;
  }

  private static void report(String what, Throwable cause) {
    System.err.println("[ServiceLoaderHelper] " + what + ": " + cause);
    if (RemoteTestNG.isDebug()) {
      cause.printStackTrace();
    }
  }

  // Parse a single line from the given configuration file, adding the name
  // on the line to the names list.
  //
  private static int parseLine(Class<?> service, URL u, BufferedReader r, int lc, List<String> names)
      throws IOException, ServiceConfigurationError {
    String ln = r.readLine();
    if (ln == null) {
      return -1;
    }
    int ci = ln.indexOf('#');
    if (ci >= 0) {
      ln = ln.substring(0, ci);
    }
    ln = ln.trim();
    int n = ln.length();
    if (n != 0) {
      if ((ln.indexOf(' ') >= 0) || (ln.indexOf('\t') >= 0)) {
        fail(service, u, lc, "Illegal configuration-file syntax");
      }
      int cp = ln.codePointAt(0);
      if (!Character.isJavaIdentifierStart(cp)) {
        fail(service, u, lc, "Illegal provider-class name: " + ln);
      }
      for (int i = Character.charCount(cp); i < n; i += Character.charCount(cp)) {
        cp = ln.codePointAt(i);
        if (!Character.isJavaIdentifierPart(cp) && (cp != '.')) {
          fail(service, u, lc, "Illegal provider-class name: " + ln);
        }
      }
      if (!names.contains(ln)) {
        names.add(ln);
      }
    }
    return lc + 1;
  }

  private static void fail(Class<?> service, String msg) throws ServiceConfigurationError {
    throw new ServiceConfigurationError(service.getName() + ": " + msg);
  }

  private static void fail(Class<?> service, URL u, int line, String msg) throws ServiceConfigurationError {
    fail(service, u + ":" + line + ": " + msg);
  }
}
