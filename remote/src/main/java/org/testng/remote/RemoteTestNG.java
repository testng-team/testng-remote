package org.testng.remote;

import com.beust.jcommander.ParameterException;

import org.testng.TestNG;
import org.testng.remote.support.RemoteTestNGFactory;
import org.testng.remote.support.ServiceLoaderHelper;
import org.testng.shaded.osgi.framework.Version;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.net.URL;
import java.net.URLClassLoader;
import java.net.URLConnection;
import java.security.CodeSource;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.Map.Entry;
import java.util.Properties;
import java.util.ServiceConfigurationError;
import java.util.jar.Attributes;
import java.util.jar.Manifest;

public class RemoteTestNG {

    // The following constants are referenced by the Eclipse plug-in, make sure you
    // modify the plug-in as well if you change any of them.
    public static final String DEBUG_PORT = "12345";
    public static final String DEBUG_SUITE_FILE = "testng-customsuite.xml";
    public static final String DEBUG_SUITE_DIRECTORY = System.getProperty("java.io.tmpdir");
    public static final String PROPERTY_DEBUG = "testng.eclipse.debug";
    public static final String PROPERTY_VERBOSE = "testng.eclipse.verbose";
    // End of Eclipse constants.

    private static final String POM_PROPERTIES =
        "META-INF/maven/org.testng/testng/pom.properties";

    /** For a TestNG without version, from 2.4 to 5.1: the same adapter runs them all. */
    private static final Version UNKNOWN_OLD_VERSION = new Version(4, 4, 7);

    /** For TestNG 2.0 and 2.1, which have no version either. */
    private static final Version OLDEST_VERSION = new Version(2, 0, 0);

    private static boolean m_debug;

    public static void main(String[] args) throws ParameterException {
        if (isDebug()) {
            dumpRevision();
        }

        RemoteArgs ra = new RemoteArgs();
        TestNGArgs testNGArgs = TestNGArgs.parse(ra, args);

        Version ver = ra.version;
        if (ver == null) {
          // no version specified on cli, detect ourself
          ver = getTestNGVersion();
        }

        p("detected TestNG version " + ver);
        RemoteTestNGFactory factory;
        try {
            factory = ServiceLoaderHelper.getFirst(ver);
        } catch (Exception | ServiceConfigurationError | LinkageError e) {
            // ServiceLoader reports a broken provider as an Error.
            if (isDebug()) {
                e.printStackTrace();
            }

            // for issue #29, give it 2nd try by manually scanning the jars on classpath
            factory = ServiceLoaderHelper.getFirstQuietly(ver);
        }

        IRemoteTestNG remoteTestNg = factory.createRemoteTestNG();
        remoteTestNg.dontExit(ra.dontExit);

        boolean debug = ra.debug || testNGArgs.debug;
        m_debug = debug;
        remoteTestNg.setDebug(debug);
        remoteTestNg.setAck(ra.ack);

        initAndRun(remoteTestNg, args, ra, testNGArgs);
    }

    /**
     * Get the version of TestNG on classpath.
     * 
     * @return the Version of TestNG, or {@code null} to use the newest adapter
     * @throws RuntimeException if can't recognize the TestNG version on classpath. 
     */
    private static Version getTestNGVersion() {
      // First, because the rest of this method needs org.testng.TestNG. TestNG 2.4 to 4.x have both.
      if (!hasClass("org.testng.TestNG") && hasClass("com.beust.testng.TestNG")) {
        p("TestNG is older than 2.4: its package is com.beust.testng");
        return OLDEST_VERSION;
      }

      String strVer = null;
      // Version may come from another jar than TestNG; then trust TestNG's own jar first.
      boolean isForeign = false;
      try {
        Class<?> clazz = Class.forName("org.testng.internal.Version");
        isForeign = !isFromTestNGCodeSource(clazz);
        strVer = getVersionFromClass(clazz);
        if (!isForeign) {
          return toVersion(strVer);
        }
      } catch (Exception | LinkageError e) {
        // LinkageError: Version may come from a jar built for a newer Java.
        p("failed to get TestNG version from class: " + e.getClass().getCanonicalName() + ": "
            + e.getMessage());
        if (isVerbose()) {
          e.printStackTrace();
        }
      }

      try {
        Version ver = parseVersionFromTestNGJar();
        // Split builds keep Version apart from TestNG, with no metadata in TestNG's location.
        if (ver == null && isForeign) {
          ver = toVersionOrNull(strVer);
        }
        // Another jar cannot give the version of an unreleased TestNG; its resource folders can.
        boolean skipJars = isUnreleased(strVer) && getLocation(TestNG.class) != null;
        if (ver == null) {
          ver = parseVersionFromPom(skipJars);
        }
        if (ver == null) {
          ver = parseVersionFromManifest(skipJars);
        }
        if (ver != null) {
          return ver;
        }
      } catch (Exception ex) {
        if (isDebug()) {
          ex.printStackTrace();
        }
      }

      if (isUnreleased(strVer)) {
        // #36. "[WORKING]" means 7.4+: null selects the newest adapter.
        // DEV-SNAPSHOT builds without a manifest date from 6.12 to 7.0.
        return strVer.contains("DEV-SNAPSHOT") ? new Version(6, 12, 0) : null;
      }

      // TestNG had no version in its jar before 5.5, and in some later releases.
      if (hasClass("org.testng.TestNGCommandLineArgs") && !hasClass("org.testng.CommandLineArgs")) {
        p("the version of TestNG is unknown, but it is older than 5.13");
        return UNKNOWN_OLD_VERSION;
      }

      throw new RuntimeException("Can't recognize the TestNG version on classpath."
          + " Please make sure that there's a supported TestNG version (aka. >= 2.0.0) on your project.");
    }

    private static boolean hasClass(String name) {
      try {
        Class.forName(name, false, RemoteTestNG.class.getClassLoader());
        return true;
      } catch (ClassNotFoundException | LinkageError e) {
        return false;
      }
    }

    private static boolean isUnreleased(String strVer) {
      return strVer != null && (strVer.contains("DEV-SNAPSHOT") || strVer.equals("[WORKING]"));
    }

    /**
     * use reflection to read org.testng.internal.Version.VERSION for reason of:
     * <ul>
     * <li>1. bypass the javac compile time constant substitution</li>
     * <li>2. org.testng.internal.Version is available since version 6.6</li>
     * </ul>
     * 
     * @return
     * @throws Exception
     */
    private static String getVersionFromClass(Class<?> clazz) throws Exception {
      if (isDebug()) {
        logCodeSource(clazz);
        logCodeSource(TestNG.class);
      }
      Field field = clazz.getDeclaredField("VERSION");
      return (String) field.get(null);
    }

    private static void logCodeSource(Class<?> clazz) {
      CodeSource codeSource = clazz.getProtectionDomain().getCodeSource();
      if (codeSource != null) {
        p("loaded class " + clazz.getCanonicalName() + " at " + codeSource.getLocation());
      }
    }

    private static URL getLocation(Class<?> clazz) {
      CodeSource codeSource = clazz.getProtectionDomain().getCodeSource();
      return codeSource == null ? null : codeSource.getLocation();
    }

    private static boolean isFromTestNGCodeSource(Class<?> clazz) {
      URL testng = getLocation(TestNG.class);
      URL other = getLocation(clazz);
      return testng == null || other == null || testng.toString().equals(other.toString());
    }

    /**
     * Look up a resource in the same jar/directory that provided the loaded TestNG classes,
     * so another TestNG jar on the classpath cannot supply the version.
     */
    private static URL findTestNGResource(String resourceName) throws IOException {
      URL location = getLocation(TestNG.class);
      if (location == null) {
        return null;
      }
      try (URLClassLoader loader = new URLClassLoader(new URL[] {location}, null)) {
        URL url = loader.findResource(resourceName);
        // The loader also follows the jar's manifest Class-Path.
        return url != null && isWithin(url, location) ? url : null;
      }
    }

    private static boolean isWithin(URL url, URL location) {
      String resource = url.toString();
      return resource.startsWith("jar:" + location + "!/") || resource.startsWith(location.toString());
    }

    private static Version parseVersionFromTestNGJar() throws IOException {
      Version ver = null;
      URL pom = findTestNGResource(POM_PROPERTIES);
      if (pom != null) {
        ver = parseVersionFromPom(pom);
      }
      if (ver == null) {
        URL manifest = findTestNGResource("META-INF/MANIFEST.MF");
        if (manifest != null) {
          ver = parseVersionFromManifest(manifest, true);
        }
      }
      return ver;
    }

    /**
     * Parse the version from pom.properties.
     * <p>
     * for testng version < 6.6, since ClassNotFound: org.testng.internal.Version,
     * parse the version from 'META-INF/maven/org.testng/testng/pom.properties' of testng jar on classpath
     * </p>
     * 
     * @return the testng version, or {@code null} if not found.
     * @throws Exception
     */
    private static Version parseVersionFromPom(boolean skipJars) throws Exception {
      p("now trying to parse the version from pom.properties");

      // assume this is the same classLoader loading the TestNG classes
      ClassLoader cl = RemoteTestNG.class.getClassLoader();

      Enumeration<URL> resources = cl.getResources(POM_PROPERTIES);
      Version ver = null;
      while (resources.hasMoreElements()) {
        URL url = resources.nextElement();
        if (skipJars && isInJar(url)) {
          if (isVerbose()) {
            p("ignoring jar metadata for an unreleased TestNG: " + url);
          }
        }
        else if (ver == null) {
          ver = parseVersionFromPom(url);
        }
        else {
          p("find more testng pom.properties but ignored: " + url);
        }
      }

      return ver;
    }

    private static Version parseVersionFromPom(URL url) throws IOException {
      Properties props = new Properties();
      try (InputStream in = openUncached(url)) {
        props.load(in);
      } catch (IOException | IllegalArgumentException e) {
        p("ignoring unreadable " + url + ": " + e.getMessage());
        return null;
      }
      p("parsing TestNG version at " + url);
      return toVersionOrNull(props.getProperty("version"));
    }

    /**
     * Parse the version from MANIFEST.MF
     * <p>
     * in PR https://github.com/cbeust/testng/pull/1124, `public static final String VERSION = "DEV-SNAPSHOT";`, 
     * method {@link #parseVersionFromClass()} can't get the exact version when launch the tests of TestNG itself in Eclipse,
     * the workaround here is to parse the MANIFEST.MF to get the version.
     * </p>
     * 
     * @return the testng version, or {@code null} if not found.
     * @throws Exception
     */
    private static Version parseVersionFromManifest(boolean skipJars) throws Exception {
      p("now trying to parse the version from MANIFEST.MF");

      ClassLoader cl = RemoteTestNG.class.getClassLoader();

      Enumeration<URL> resources = cl.getResources("META-INF/MANIFEST.MF");
      while (resources.hasMoreElements()) {
        URL url = resources.nextElement();
        if (skipJars && isInJar(url)) {
          if (isVerbose()) {
            p("ignoring jar metadata for an unreleased TestNG: " + url);
          }
          continue;
        }
        Version ver = parseVersionFromManifest(url, false);
        if (ver != null) {
          return ver;
        }
      }

      return null;
    }

    private static boolean isInJar(URL url) {
      return "jar".equals(url.getProtocol());
    }

    // TestNG's own jar overrides Version, so only metadata naming TestNG counts there.
    private static Version parseVersionFromManifest(URL url, boolean isTestNGJar)
        throws IOException {
      Attributes mainAttrs;
      try (InputStream in = openUncached(url)) {
        mainAttrs = new Manifest(in).getMainAttributes();
      } catch (IOException e) {
        p("ignoring unreadable " + url + ": " + e.getMessage());
        return null;
      }
      if ("testng".equals(mainAttrs.getValue("Specification-Title"))) {
        p("parsing TestNG version at " + url);
        return toVersionOrNull(mainAttrs.getValue("Specification-Version"));
      }

      // 6.13.x names the bundle "testng".
      String bundle = mainAttrs.getValue("Bundle-SymbolicName");
      if ("org.testng".equals(bundle) || (isTestNGJar && "testng".equals(bundle))) {
        p("parsing TestNG version at " + url);
        return toVersionOrNull(mainAttrs.getValue("Bundle-Version"));
      }

      // A jar that only wraps TestNG.class may carry its own Implementation-Version.
      if (!isTestNGJar && "org.testng.TestNG".equals(mainAttrs.getValue("Main-Class"))) {
        p("parsing TestNG version at " + url);
        return toVersionOrNull(mainAttrs.getValue("Implementation-Version"));
      }

      return null;
    }

    // A cached jar stays open, which locks the file on Windows.
    private static InputStream openUncached(URL url) throws IOException {
      URLConnection connection = url.openConnection();
      connection.setUseCaches(false);
      return connection.getInputStream();
    }

    private static void initAndRun(IRemoteTestNG remoteTestNg, String[] args, RemoteArgs ra,
            TestNGArgs testNGArgs) {
        if (m_debug) {
            // In debug mode, override the port and the XML file to a fixed location
            ra.serPort = Integer.parseInt(DEBUG_PORT);
            testNGArgs.suiteFiles = Arrays.asList(new String[] {
                    new File(DEBUG_SUITE_DIRECTORY, DEBUG_SUITE_FILE).getPath()
            });
        }
        remoteTestNg.configure(testNGArgs);
        String host = ra.host;
        if (host == null || host.isBlank()) {
            host = testNGArgs.host;
        }
        remoteTestNg.setHost(host);
        remoteTestNg.setSerPort(ra.serPort);
        remoteTestNg.setProtocol(ra.protocol);

        remoteTestNg.setPort(testNGArgs.port);
        if (isVerbose()) {
            StringBuilder sb = new StringBuilder("Invoked with ");
            for (String s : args) {
                sb.append(s).append(" ");
            }
            p(sb.toString());
//      remoteTestNg.setVerbose(1);
//    } else {
//      remoteTestNg.setVerbose(0);
        }
        remoteTestNg.run();
//    if (m_debug) {
//      // Run in a loop if in debug mode so it is possible to run several launches
//      // without having to relauch RemoteTestNG.
//      while (true) {
//        remoteTestNg.run();
//        remoteTestNg.configure(testNGArgs);
//      }
//    } else {
//      remoteTestNg.run();
//    }
    }

    private static void p(String s) {
      System.out.println("[RemoteTestNG] " + s);
    }

    private static Version toVersionOrNull(String strVer) {
      if (strVer == null || strVer.isBlank()) {
        return null;
      }
      try {
        return toVersion(strVer);
      } catch (IllegalArgumentException e) {
        p("ignoring unparsable TestNG version: " + strVer);
        return null;
      }
    }

    static Version toVersion(String strVer) {
      // trim the version to leave digital number only
      int idx = strVer.indexOf("-");
      if (idx > 0) {
        strVer = strVer.substring(0, idx);
      }
      idx = strVer.indexOf("beta");
      if (idx > 0) {
          strVer = strVer.substring(0, idx);
      }

      return Version.parseVersion(strVer);
    }

    public static boolean isVerbose() {
        return System.getProperty(PROPERTY_VERBOSE) != null || isDebug();
    }

    public static boolean isDebug() {
        return m_debug || System.getProperty(PROPERTY_DEBUG) != null;
    }

    public static void dumpRevision() {
        ClassLoader cl = RemoteTestNG.class.getClassLoader();
        Properties props = new Properties();
        try (InputStream in = cl.getResourceAsStream("revision.properties")) {
            props.load(in);
        } catch (IOException e) {
            e.printStackTrace();
        }

        System.out.println("[RemoteTestNG] revisions:");
        for (Entry<Object, Object> entry : props.entrySet()) {
            System.out.println("\t" + entry.getKey() + "=" + entry.getValue());
        }
    }
}
