package org.testng.remote;

import com.beust.jcommander.ParameterException;

import org.testng.CommandLineArgs;
import org.testng.TestNG;
import org.testng.TestNGException;
import org.testng.remote.support.RemoteTestNGFactory;
import org.testng.remote.support.ServiceLoaderHelper;
import org.testng.shaded.osgi.framework.Version;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.net.URL;
import java.security.CodeSource;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.Map.Entry;
import java.util.Properties;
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

    private static boolean m_debug;

    public static void main(String[] args) throws ParameterException {
        if (isDebug()) {
            dumpRevision();
        }

        RemoteArgs ra = new RemoteArgs();
        TestNGArgs testNGArgs = TestNGArgs.parse(ra, args);
        CommandLineArgs cla = testNGArgs.toCommandLineArgs();

        Version ver = ra.version;
        if (ver == null) {
          // no version specified on cli, detect ourself
          ver = getTestNGVersion();
        }

        p("detected TestNG version " + ver);
        RemoteTestNGFactory factory;
        try {
            factory = ServiceLoaderHelper.getFirst(ver);
        } catch (TestNGException e) {
            throw e;
        } catch (Exception e) {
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

        initAndRun(remoteTestNg, args, cla, ra, testNGArgs);
    }

    /**
     * Get the version of TestNG on classpath.
     * 
     * @return the Version of TestNG
     * @throws RuntimeException if can't recognize the TestNG version on classpath. 
     */
    private static Version getTestNGVersion() {
      String strVer = null;
      try {
         strVer = getVersionFromClass();
         return toVersion(strVer);
      } catch (Exception e) {
        p("failed to get TestNG version from class: " + e.getClass().getCanonicalName() + ": "
            + e.getMessage());
        if (isVerbose()) {
          e.printStackTrace();
        }

        Version ver = null;
        try {
          ver = parseVersionFromPom();

          if (ver == null) {
            ver = parseVersionFromManifest();
          }
        } catch (Exception ex) {
          if (isDebug()) {
            ex.printStackTrace();
          }
        }

        if (ver != null) {
          return ver;
        }
      }

      if (strVer != null && strVer.contains("DEV-SNAPSHOT")) {
        // #36: for version contains DEV-SNAPSHOT, let ServiceLoaderHelper decide which Factory to use
        return null;
      }

      throw new RuntimeException("Can't recognize the TestNG version on classpath."
          + " Please make sure that there's a supported TestNG version (aka. >= 6.0.0) on your project.");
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
    private static String getVersionFromClass() throws Exception {
      @SuppressWarnings("rawtypes")
      Class clazz = Class.forName("org.testng.internal.Version");
      CodeSource testngCodeSource = getTestNGCodeSource();
      CodeSource versionCodeSource = clazz.getProtectionDomain().getCodeSource();
      if (isDebug()) {
        if (versionCodeSource != null) {
          p("loaded class " + clazz.getCanonicalName() + " at " + versionCodeSource.getLocation());
        }
        if (testngCodeSource != null) {
          p("loaded class " + TestNG.class.getCanonicalName() + " at " + testngCodeSource.getLocation());
        }
      }
      if (!isSameCodeSource(testngCodeSource, versionCodeSource)) {
        throw new ClassNotFoundException("org.testng.internal.Version was loaded from "
            + versionCodeSource.getLocation() + " but TestNG was loaded from "
            + testngCodeSource.getLocation() + "; multiple TestNG jars are on the classpath");
      }
      Field field = clazz.getDeclaredField("VERSION");
      return (String) field.get(null);
    }

    private static CodeSource getTestNGCodeSource() {
      return TestNG.class.getProtectionDomain().getCodeSource();
    }

    private static boolean isSameCodeSource(CodeSource first, CodeSource second) {
      if (first == null || second == null) {
        return true;
      }
      URL firstLocation = first.getLocation();
      URL secondLocation = second.getLocation();
      return firstLocation == null || secondLocation == null || firstLocation.equals(secondLocation);
    }

    /**
     * Look up a resource in the same jar/directory that provided the loaded TestNG classes,
     * so another TestNG jar on the classpath cannot supply the version.
     */
    private static URL findTestNGResource(String resourceName) {
      CodeSource codeSource = getTestNGCodeSource();
      if (codeSource == null || codeSource.getLocation() == null) {
        return null;
      }
      URL location = codeSource.getLocation();
      try {
        URL resource;
        if (location.toString().endsWith(".jar")) {
          resource = new URL("jar:" + location + "!/" + resourceName);
        } else {
          String base = location.toString();
          if (!base.endsWith("/")) {
            base += "/";
          }
          resource = new URL(new URL(base), resourceName);
        }
        try (InputStream in = resource.openStream()) {
          return resource;
        }
      } catch (IOException e) {
        if (isDebug()) {
          p("failed to find " + resourceName + " at " + location + ": " + e.getMessage());
        }
        return null;
      }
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
    private static Version parseVersionFromPom() throws Exception {
      p("now trying to parse the version from pom.properties");

      URL resource = findTestNGResource("META-INF/maven/org.testng/testng/pom.properties");
      if (resource != null) {
        Properties props = new Properties();
        try (InputStream in = resource.openStream()) {
          props.load(in);
        }
        p("parsing TestNG version at " + resource);
        return toVersion(props.getProperty("version"));
      }

      // assume this is the same classLoader loading the TestNG classes
      ClassLoader cl = RemoteTestNG.class.getClassLoader();

      Enumeration<URL> resources = cl.getResources(
          "META-INF/maven/org.testng/testng/pom.properties");
      Version ver = null;
      while (resources.hasMoreElements()) {
        URL url = resources.nextElement();
        if (ver == null) {
          Properties props = new Properties();
          try (InputStream in = url.openStream()) {
            props.load(in);
          }
  
          p("parsing TestNG version at " + url);
          ver = toVersion(props.getProperty("version"));
        }
        else {
          p("find more testng pom.properties but ignored: " + url);
        }
      }

      return ver;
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
    private static Version parseVersionFromManifest() throws Exception {
      p("now trying to parse the version from MANIFEST.MF");

      URL resource = findTestNGResource("META-INF/MANIFEST.MF");
      if (resource != null) {
        Version ver = parseVersionFromManifest(resource);
        if (ver != null) {
          return ver;
        }
      }

      ClassLoader cl = RemoteTestNG.class.getClassLoader();

      Enumeration<URL> resources = cl.getResources("META-INF/MANIFEST.MF");
      while (resources.hasMoreElements()) {
        Version ver = parseVersionFromManifest(resources.nextElement());
        if (ver != null) {
          return ver;
        }
      }

      return null;
    }

    private static Version parseVersionFromManifest(URL url) throws IOException {
      Manifest mf = new Manifest(url.openStream());
      Attributes mainAttrs = mf.getMainAttributes();
      if ("testng".equals(mainAttrs.getValue("Specification-Title"))) {
        p("parsing TestNG version at " + url);
        return toVersion(mainAttrs.getValue("Specification-Version"));
      }

      if ("org.testng".equals(mainAttrs.getValue("Bundle-SymbolicName"))) {
        p("parsing TestNG version at " + url);
        return toVersion(mainAttrs.getValue("Bundle-Version"));
      }

      if ("org.testng.TestNG".equals(mainAttrs.getValue("Main-Class"))) {
        p("parsing TestNG version at " + url);
        return toVersion(mainAttrs.getValue("Implementation-Version"));
      }

      return null;
    }

    private static void initAndRun(IRemoteTestNG remoteTestNg, String[] args, CommandLineArgs cla, RemoteArgs ra,
            TestNGArgs testNGArgs) {
        if (m_debug) {
            // In debug mode, override the port and the XML file to a fixed location
            ra.serPort = Integer.parseInt(DEBUG_PORT);
            cla.suiteFiles = Arrays.asList(new String[] {
                    new File(DEBUG_SUITE_DIRECTORY, DEBUG_SUITE_FILE).getPath()
            });
        }
        remoteTestNg.configure(cla);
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
        // TestNG 8.0 removed this check. Without any test to run, run() prints a message.
        if (hasCommandLineValidation()) {
            AbstractRemoteTestNG.validateCommandLineParameters(cla);
        }
        remoteTestNg.run();
//    if (m_debug) {
//      // Run in a loop if in debug mode so it is possible to run several launches
//      // without having to relauch RemoteTestNG.
//      while (true) {
//        remoteTestNg.run();
//        remoteTestNg.configure(cla);
//      }
//    } else {
//      remoteTestNg.run();
//    }
    }

    private static boolean hasCommandLineValidation() {
        try {
            TestNG.class.getDeclaredMethod("validateCommandLineParameters", CommandLineArgs.class);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private static void p(String s) {
      System.out.println("[RemoteTestNG] " + s);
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
