package org.testng.compat;

import java.io.DataInputStream;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/**
 * Runs the second consumer with each TestNG version, in this JVM.
 *
 * <p>TestNG and the tests are in one class loader. This module and the consumer are in a child of it,
 * and the parent cannot see them, as in a Gradle worker.
 */
public class CompatTest {

  private static final File JARS = new File(System.getProperty("testng.jars"));
  private static final File SUPPORT_JARS = new File(System.getProperty("support.jars"));
  private static final File CLASSES = new File(System.getProperty("classes"));
  private static final File TEST_CLASSES = new File(System.getProperty("test.classes"));

  private static final List<String> LIFECYCLE =
      Arrays.asList("sample.Lifecycle", "sample.FailingConfiguration");

  @DataProvider
  public Object[][] versions() throws Exception {
    List<Object[]> result = new ArrayList<>();
    File[] jars = JARS.listFiles();
    Assert.assertTrue(jars.length >= 14, "TestNG versions in " + JARS + ": " + jars.length);
    for (File jar : jars) {
      if (canRun(jar)) {
        result.add(new Object[] {jar.getName().replaceAll("^testng-|\\.jar$", "")});
      }
    }
    return result.toArray(new Object[0][]);
  }

  /** TestNG needs Java 11 since 7.6, and Java 21 since 8.0. */
  private static boolean canRun(File jar) throws Exception {
    try (URLClassLoader loader = new URLClassLoader(new URL[] {toUrl(jar)}, null);
        DataInputStream in = new DataInputStream(open(loader))) {
      in.readInt(); // the magic number
      in.readUnsignedShort(); // the minor version
      return in.readUnsignedShort() <= (int) Double.parseDouble(
          System.getProperty("java.class.version"));
    }
  }

  private static InputStream open(URLClassLoader loader) {
    return loader.getResourceAsStream("org/testng/TestNG.class");
  }

  @Test(dataProvider = "versions")
  public void consumerGetsTheSameEvents(String version) throws Exception {
    List<String> events = run(version, LIFECYCLE, "");

    Set<String> expected = new TreeSet<>(Arrays.asList(
        "suite started: Native suite",
        "test started: Native test",
        "configuration passed: beforeClass",
        "method started: fails",
        "failed: fails",
        "method started: passes",
        "passed: passes",
        "method started: hasRows[a]",
        "passed: hasRows[a]",
        "method started: hasRows[b]",
        "passed: hasRows[b]",
        "configuration passed: afterMethod",
        "skipped: isSkipped",
        "configuration failed: failingConfiguration",
        "skipped: skippedTest",
        "test finished: Native test",
        "suite finished: Native suite",
        "status 3"));
    if (hasType(version, "org.testng.IConfigurationListener")) {
      expected.addAll(Arrays.asList(
          "configuration started: beforeClass",
          "configuration started: afterMethod",
          "configuration started: failingConfiguration"));
    }
    if (hasClassEvents(version)) {
      for (String name : LIFECYCLE) {
        expected.add("class started: " + name);
        expected.add("class finished: " + name);
      }
    }
    Set<String> actual = new TreeSet<>(events);
    // TestNG changed these events, and this module does not hide it.
    actual.removeIf(event -> event.endsWith("skippedConfiguration")
        || event.equals("method started: isSkipped")
        || event.equals("method started: skippedTest"));
    Assert.assertEquals(actual, expected);
    Assert.assertEquals(events.get(0), "suite started: Native suite");
  }

  @Test(dataProvider = "versions")
  public void consumerRunsSuiteFiles(String version) throws Exception {
    File suite = new File(TEST_CLASSES, "all-samples.xml");
    List<String> events =
        run(version, Collections.<String>emptyList(), suite.getPath());

    Assert.assertTrue(events.contains("suite started: All samples"), events.toString());
    Assert.assertTrue(events.contains("test finished: Rescuing"), events.toString());
  }

  @Test(dataProvider = "versions")
  public void consumerKeepsTheListenersOfTheUser(String version) throws Exception {
    List<String> events =
        run(version, Collections.singletonList("sample.Lifecycle"), "", "sample.KeepOneMethod");

    Assert.assertTrue(events.contains("passed: passes"), events.toString());
    Assert.assertFalse(events.contains("passed: hasRows[a]"), events.toString());
  }

  /** Since 6.10 at the latest, TestNG keeps one listener of each class. */
  @Test(dataProvider = "versions")
  public void consumerKeepsListenersWithTheSameInterfaces(String version) throws Exception {
    String[] listeners = {"sample.FirstListener", "sample.SecondListener"};
    for (String listener : listeners) {
      System.clearProperty(listener);
    }

    run(version, Collections.singletonList("sample.Lifecycle"), "", listeners);

    for (String listener : listeners) {
      Assert.assertEquals(System.clearProperty(listener), "called", listener);
    }
  }

  /** The listener comes from an annotation, so TestNG adds it after the one of the consumer. */
  @Test(dataProvider = "orders")
  public void consumerSeesTheChangedResult(String before, String after) throws Exception {
    if (!canRun(jarOf("7.13.0"))) {
      throw new SkipException("TestNG 7.13 needs Java 11");
    }
    String previous = System.getProperty(JvmListenerOrder.PROPERTY);
    try {
      setOrder(before);
      List<String> events = run("7.13.0", Collections.singletonList("sample.Rescuing"), "");

      Assert.assertTrue(events.contains("passed: isRescued"), events.toString());
      Assert.assertEquals(System.getProperty(JvmListenerOrder.PROPERTY), after);
    } finally {
      setOrder(previous);
    }
  }

  /** The value that the property already has, and the one after the call. */
  @DataProvider
  public Object[][] orders() {
    return new Object[][] {
      {null, "com.intellij.rt.*,org.testng.compat.*"},
      {"", "org.testng.compat.*"},
      {"com.acme.*, org.other.*,", "com.acme.*,org.other.*,org.testng.compat.*"},
      {"org.testng.compat.*,com.acme.*", "org.testng.compat.*,com.acme.*"},
    };
  }

  private static void setOrder(String value) {
    if (value == null) {
      System.clearProperty(JvmListenerOrder.PROPERTY);
    } else {
      System.setProperty(JvmListenerOrder.PROPERTY, value);
    }
  }

  @Test(dataProvider = "versions")
  public void listenerCanBeInAChildClassLoader(String version) throws Exception {
    List<String> events = new ArrayList<>();
    Consumer<String> report = events::add;
    ClassLoader previous = Thread.currentThread().getContextClassLoader();
    try (URLClassLoader application = createApplicationLoader(version);
        URLClassLoader consumer = createConsumerLoader(application);
        URLClassLoader child = new URLClassLoader(new URL[] {toUrl(TEST_CLASSES)}, consumer)) {
      Thread.currentThread().setContextClassLoader(application);
      Class<?> runner = child.loadClass("childonly.ChildRunner");
      Assert.assertSame(runner.getClassLoader(), child);
      runner.getMethod("run", Class.class, Consumer.class, String.class)
          .invoke(null, application.loadClass("sample.Lifecycle"), report, createOutput());
    } finally {
      Thread.currentThread().setContextClassLoader(previous);
    }

    Assert.assertEquals(
        new TreeSet<>(events),
        new TreeSet<>(Arrays.asList(
            "test started",
            "configuration passed: beforeClass",
            "configuration passed: afterMethod",
            "test finished")));
  }

  @Test(dataProvider = "versions")
  public void errorsReachTheConsumer(String version) throws Exception {
    try {
      run(version, LIFECYCLE, "", "sample.FailingSuiteListener");
    } catch (IllegalStateException e) {
      Assert.assertEquals(e.getMessage(), "from the listener");
      return;
    }
    Assert.fail("no exception");
  }

  @Test(dataProvider = "versions")
  public void secondBridgeOfTheSameClassIsRefused(String version) throws Exception {
    Assert.assertEquals(probe(version, "listeners", "2"), "IllegalStateException");
  }

  @DataProvider
  public Object[][] settings() {
    String factory = "org.testng.internal.thread.DefaultThreadPoolExecutorFactory";
    return new Object[][] {
      {"6.0", "groupByInstances", "true", "UnsupportedFeatureException"},
      {"6.3.1", "groupByInstances", "true", "ok"},
      {"6.3.1", "configFailurePolicy", "continue", "ok"},
      {"7.13.0", "configFailurePolicy", "continue", "ok"},
      {"7.13.0", "configFailurePolicy", "wrong", "IllegalArgumentException"},
      {"6.3.1", "parallel", "methods", "ok"},
      {"7.13.0", "parallel", "methods", "ok"},
      {"6.14.3", "threadPoolFactory", "org.testng.TestNG", "UnsupportedFeatureException"},
      {"7.5.1", "threadPoolFactory", factory, "ok"},
      {"7.13.0", "threadPoolFactory", "org.testng.TestNG", "IllegalArgumentException"},
    };
  }

  @Test(dataProvider = "settings")
  public void settingWorksOrFails(String version, String setting, String value, String expected)
      throws Exception {
    if (!canRun(jarOf(version))) {
      throw new SkipException("TestNG " + version + " needs a later Java");
    }
    Assert.assertEquals(probe(version, setting, value), expected);
  }

  private static Object probe(String version, String setting, String value) throws Exception {
    try (URLClassLoader application = createApplicationLoader(version);
        URLClassLoader consumer = createConsumerLoader(application)) {
      return consumer.loadClass("nativerunner.SettingsProbe")
          .getMethod("apply", String.class, String.class)
          .invoke(null, setting, value);
    }
  }

  private static List<String> run(
      String version, List<String> classes, String suite, String... listeners) throws Exception {
    List<String> events = Collections.synchronizedList(new ArrayList<String>());
    Consumer<String> report = events::add;
    ClassLoader previous = Thread.currentThread().getContextClassLoader();
    try (URLClassLoader application = createApplicationLoader(version);
        URLClassLoader consumer = createConsumerLoader(application)) {
      Thread.currentThread().setContextClassLoader(application);
      Object runner = consumer.loadClass("nativerunner.NativeRunner")
          .getConstructor(ClassLoader.class, Consumer.class)
          .newInstance(application, report);
      List<String> suites =
          suite.isEmpty() ? Collections.<String>emptyList() : Collections.singletonList(suite);
      try {
        runner.getClass()
            .getMethod("run", List.class, List.class, List.class, String.class)
            .invoke(runner, classes, suites, Arrays.asList(listeners), createOutput());
      } catch (InvocationTargetException e) {
        if (e.getCause() instanceof Exception) {
          throw (Exception) e.getCause();
        }
        throw (Error) e.getCause();
      }
    } finally {
      Thread.currentThread().setContextClassLoader(previous);
    }
    return events;
  }

  private static String createOutput() throws Exception {
    return Files.createTempDirectory(JARS.getParentFile().toPath(), "output").toString();
  }

  /** Has TestNG and the tests. It refuses the classes that belong to the runner. */
  private static URLClassLoader createApplicationLoader(String version) throws Exception {
    List<URL> urls = new ArrayList<>();
    urls.add(toUrl(jarOf(version)));
    urls.add(toUrl(TEST_CLASSES));
    for (File jar : SUPPORT_JARS.listFiles()) {
      urls.add(toUrl(jar));
    }
    // The parent has the JDK only.
    ClassLoader jdk = ClassLoader.getSystemClassLoader().getParent();
    return createLoader(urls, jdk, "nativerunner.", "org.testng.compat.", "childonly.");
  }

  private static URLClassLoader createConsumerLoader(ClassLoader application) throws Exception {
    return createLoader(
        Arrays.asList(toUrl(CLASSES), toUrl(TEST_CLASSES)), application, "childonly.");
  }

  private static URLClassLoader createLoader(
      List<URL> urls, ClassLoader parent, String... refusedPackages) {
    return new URLClassLoader(urls.toArray(new URL[0]), parent) {
      @Override
      protected Class<?> findClass(String name) throws ClassNotFoundException {
        for (String refused : refusedPackages) {
          if (name.startsWith(refused)) {
            throw new ClassNotFoundException(name);
          }
        }
        return super.findClass(name);
      }
    };
  }

  private static boolean hasType(String version, String name) throws Exception {
    try (URLClassLoader loader = createApplicationLoader(version)) {
      loader.loadClass(name);
      return true;
    } catch (ClassNotFoundException e) {
      return false;
    }
  }

  private static boolean hasClassEvents(String version) throws Exception {
    try (URLClassLoader loader = createApplicationLoader(version)) {
      loader.loadClass("org.testng.IClassListener")
          .getMethod("onBeforeClass", loader.loadClass("org.testng.ITestClass"));
      return true;
    } catch (ClassNotFoundException | NoSuchMethodException e) {
      return false;
    }
  }

  private static File jarOf(String version) {
    File result = new File(JARS, "testng-" + version + ".jar");
    Assert.assertTrue(result.exists(), "missing " + result);
    return result;
  }

  private static URL toUrl(File file) throws Exception {
    return file.toURI().toURL();
  }
}
