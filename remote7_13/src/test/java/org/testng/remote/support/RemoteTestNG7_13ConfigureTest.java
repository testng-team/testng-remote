package org.testng.remote.support;

import org.testng.Assert;
import org.testng.TestNG;
import org.testng.TestNGException;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.testng.remote.ConfiguredByTestNG;
import org.testng.remote.TestNGArgsParser;

import test.remote.sample.OptionValues;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Compares {@link RemoteTestNG7_13#configure} with <code>TestNG.configure(CommandLineArgs)</code>.
 *
 * <p>TestNG 9.0 removes the second one, so this test cannot run with it.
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

    Assert.assertEquals(actual, state(ConfiguredByTestNG.with((options + " " + SUITE).split(" "))));
    Assert.assertNotEquals(actual, stateAfter(SUITE), options + " has no effect");
  }

  @Test
  public void noOptionGivesTheSameStateAsInTestNG() throws Exception {
    Assert.assertEquals(stateAfter(SUITE), state(ConfiguredByTestNG.with(SUITE)));
  }

  /** Fails when TestNG adds an option that the adapter does not know. */
  @Test
  public void everyOptionOfTestNGIsCompared() throws Exception {
    // This option has no effect in TestNG.
    Collection<String> compared = TestNGArgsParser.fieldsSetBy("-mixed");
    for (Object[] row : options()) {
      compared.addAll(TestNGArgsParser.fieldsSetBy(((String) row[0]).split(" ")));
    }

    Assert.assertEquals(ConfiguredByTestNG.optionsMissingIn(compared).toString(), "[]");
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
    remote.configure(TestNGArgsParser.parse(options.split(" ")));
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
