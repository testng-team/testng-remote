package org.testng.remote.support;

import org.testng.Assert;
import org.testng.TestNG;
import org.testng.TestNGException;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.testng.remote.TestNGArgs;

import test.remote.sample.OptionValues;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.stream.Stream;

/**
 * Compares {@link RemoteTestNG7_13#configure} with the command line of TestNG, which does the same as
 * <code>TestNG.configure(CommandLineArgs)</code> and stays in TestNG 9.0.
 */
public class RemoteTestNG7_13ConfigureTest {

  private static final String SUITE = "suite.xml";

  @DataProvider
  public Object[][] options() {
    return Stream.of(
        "-verbose 3", "-log 2", "-d out", "-groups a,b", "-excludegroups c",
        "-listener " + OptionValues.Listener.class.getName(),
        "-listener " + OptionValues.Listener.class.getName() + ";" + String.class.getName(),
        "-listenercomparator " + OptionValues.Comparator.class.getName(),
        "-listenerfactory " + OptionValues.ListenerFactory.class.getName(),
        "-methodselectors a.B:4,a.C:5",
        "-objectfactory " + OptionValues.ObjectFactory.class.getName(),
        "-parallel methods", "-configfailurepolicy continue", "-threadcount 7",
        "-dataproviderthreadcount 8", "-suitename s", "-testname t",
        "-reporter " + OptionValues.Reporter.class.getName(),
        "-usedefaultlisteners false", "-skipfailedinvocationcounts",
        "-testclass test/remote/sample/PassingSample.class,test.remote.sample.ParallelSample",
        "-testpackages a.b,a.c", "-testnames x,y", "-testnames x -ignoreMissedTestNames",
        "-testjar some.jar", "-xmlpathinjar other.xml",
        "-testrunfactory " + OptionValues.RunnerFactory.class.getName(),
        "-methods a.B.c,a.B.d", "-suitethreadpoolsize 3", "-randomizesuites", "-alwaysrunlisteners",
        "-threadpoolfactoryclass " + OptionValues.ExecutorFactory.class.getName(),
        "-dependencyinjectorfactory " + OptionValues.InjectorFactory.class.getName(),
        "-failwheneverythingskipped", "-spilistenerstoskip a.B,a.C", "-overrideincludedmethods",
        "-includeAllDataDrivenTestsWhenSkipping", "-emptydataproviderbehavior ignore",
        "-propagateDataProviderFailureAsTestFailure", "-generateResultsPerSuite",
        "-shareThreadPoolForDataProviders", "-useGlobalThreadPool", "other.xml")
        .map(options -> new Object[] {options}).toArray(Object[][]::new);
  }

  @Test(dataProvider = "options")
  public void anOptionHasTheSameEffectAsInTestNG(String options) throws Exception {
    Map<String, String> actual = stateAfter(options + " " + SUITE);

    Assert.assertEquals(actual, state(ConfiguredByCli.with((options + " " + SUITE).split(" "))));
    Assert.assertNotEquals(actual, stateAfter(SUITE), options + " has no effect");
  }

  @DataProvider
  public Object[][] combinedOptions() {
    String listener = " -listener " + OptionValues.Listener.class.getName();
    String objectFactory = " -objectfactory " + OptionValues.ObjectFactory.class.getName();
    String reporter = " -reporter " + OptionValues.Reporter.class.getName();
    return new Object[][] {
      {"-listenerfactory " + OptionValues.ListenerFactory.class.getName() + listener
          + objectFactory + reporter + " -listenercomparator "
          + OptionValues.Comparator.class.getName()},
      {"-testclass test.remote.sample.PassingSample -testpackages a.b -groups g -methods a.B.c"
          + listener + objectFactory + " -usedefaultlisteners false -parallel tests -threadcount 2"},
    };
  }

  @Test(dataProvider = "combinedOptions")
  public void combinedOptionsHaveTheSameEffectAsInTestNG(String options) throws Exception {
    OptionValues.ObjectFactory.CREATED.clear();
    Map<String, String> expected = state(ConfiguredByCli.with((options + " " + SUITE).split(" ")));
    List<String> expectedObjects = new ArrayList<>(OptionValues.ObjectFactory.CREATED);
    OptionValues.ObjectFactory.CREATED.clear();

    Assert.assertEquals(stateAfter(options + " " + SUITE), expected);
    Assert.assertEquals(OptionValues.ObjectFactory.CREATED, expectedObjects);
  }

  @DataProvider
  public Object[][] malformedOptions() {
    String listener = OptionValues.Listener.class.getName();
    return Stream.of(
        "-methodselectors a.B::4", "-methodselectors a.B:4:", "-methodselectors :4",
        "-methodselectors a.B:", "-methodselectors a.B", "-methodselectors a.B:x",
        "-methodselectors ,a.B:4,", "-listener ," + listener, "-listener " + listener + ",",
        "-listener " + listener + ";;" + listener, "-listener no.Such",
        "-testclass ,test.remote.sample.PassingSample,", "-testpackages ,a.b,,a.c",
        "-testnames ,x,", "-spilistenerstoskip ,a.B,", "-listenerfactory no.Such",
        "-listenerfactory java.lang.String", "-objectfactory no.Such")
        .map(options -> new Object[] {options}).toArray(Object[][]::new);
  }

  @Test(dataProvider = "malformedOptions")
  public void aMalformedValueHasTheSameEffectAsInTestNG(String options) {
    String[] args = (options + " " + SUITE).split(" ");

    Assert.assertEquals(outcome(() -> stateAfter(options + " " + SUITE)),
        outcome(() -> state(ConfiguredByCli.with(args))));
  }

  @DataProvider
  public Object[][] skipCallerClassLoader() {
    return new Object[][] {{"true", false}, {"false", true}, {null, true}};
  }

  // With this property, TestNG loads the classes only with the context class loader.
  @Test(dataProvider = "skipCallerClassLoader")
  public void respectsTheClassLoaderPolicyOfTestNG(String skip, boolean isLoaded) throws Exception {
    String key = "skip.caller.clsLoader";
    String options = "-testclass test.remote.sample.PassingSample";
    String previous = System.getProperty(key);
    ClassLoader context = Thread.currentThread().getContextClassLoader();
    try (URLClassLoader empty = new URLClassLoader(new URL[0], null)) {
      setOrClear(key, skip);
      Thread.currentThread().setContextClassLoader(empty);

      String actual = outcome(() -> stateAfter(options));
      String expected = outcome(() -> state(ConfiguredByCli.with(options.split(" "))));

      Assert.assertEquals(actual, expected);
      Assert.assertEquals(!actual.contains("Cannot load class"), isLoaded, actual);
    } finally {
      Thread.currentThread().setContextClassLoader(context);
      setOrClear(key, previous);
    }
  }

  private static void setOrClear(String key, String value) {
    if (value == null) {
      System.clearProperty(key);
    } else {
      System.setProperty(key, value);
    }
  }

  private static String outcome(Callable<Map<String, String>> configuration) {
    try {
      return configuration.call().toString();
    } catch (Exception e) {
      return e.getClass().getName() + e.getMessage();
    }
  }

  @Test
  public void noOptionGivesTheSameStateAsInTestNG() throws Exception {
    Assert.assertEquals(stateAfter(SUITE), state(ConfiguredByCli.with(SUITE)));
  }

  /** Fails when TestNG adds an option that the adapter does not know. */
  @Test
  public void everyOptionOfTestNGIsCompared() throws Exception {
    Collection<String> compared = new TreeSet<>();
    for (Object[] row : options()) {
      compared.addAll(ConfiguredByCli.fieldsSetBy(((String) row[0]).split(" ")));
    }

    Assert.assertEquals(ConfiguredByCli.optionsMissingIn(compared).toString(), "[]");
  }

  @DataProvider
  public Object[][] errors() {
    return new Object[][] {
      {"-junit " + SUITE, "This version of TestNG does not support the option -junit"},
      {"-parallel unknown " + SUITE, "Invalid value for the option -parallel: unknown"},
      {"-testclass no.Such", "Cannot load class from file: no.Such"},
      {"-verbose 1",
          "You need to specify at least one testng.xml, one class or one method"},
      {"-testclass ,", "You need to specify at least one testng.xml, one class or one method"},
      {"-groups a -methods a.B.c", "Groups option should be used with testclass option"},
    };
  }

  @Test(dataProvider = "errors")
  public void refusesAWrongCommandLine(String options, String message) {
    TestNGException error = Assert.expectThrows(TestNGException.class, () -> stateAfter(options));

    Assert.assertTrue(error.getMessage().contains(message), error.getMessage());
  }

  private static Map<String, String> stateAfter(String options) throws Exception {
    RemoteTestNG7_13 remote = new RemoteTestNG7_13();
    remote.configure(TestNGArgs.parse(options.split(" ")));
    return state(remote);
  }

  private static Map<String, String> state(TestNG testng) throws Exception {
    Map<String, String> result = new TreeMap<>();
    addState(TestNG.class, testng, "", result);
    return result;
  }

  private static void addState(Class<?> type, Object object, String prefix,
      Map<String, String> result) throws Exception {
    for (Field field : type.getDeclaredFields()) {
      if (Modifier.isStatic(field.getModifiers())) {
        continue;
      }
      field.setAccessible(true);
      Object value = field.get(object);
      if (field.getName().equals("m_configuration")) {
        addState(value.getClass(), value, "configuration.", result);
      } else {
        result.put(prefix + field.getName(), describe(value));
      }
    }
  }

  // Two runs create different objects, so this gives only the class of an object without a value.
  private static String describe(Object value) {
    if (value instanceof Object[]) {
      return describe(Arrays.asList((Object[]) value));
    }
    if (value instanceof Collection) {
      StringBuilder result = new StringBuilder("[");
      ((Collection<?>) value).forEach(item -> result.append(describe(item)).append(", "));
      return result.append("]").toString();
    }
    if (value instanceof Map) {
      Map<String, String> result = new TreeMap<>();
      ((Map<?, ?>) value).forEach((key, item) -> result.put(describe(key), describe(item)));
      return result.toString();
    }
    if (value instanceof org.testng.xml.XmlPackage) {
      return ((org.testng.xml.XmlPackage) value).getName();
    }
    boolean hasValue = value == null || value instanceof String || value instanceof Number
        || value instanceof Boolean || value instanceof Enum || value instanceof Class;
    return hasValue ? String.valueOf(value) : value.getClass().getName();
  }
}
