package org.testng.remote;

import com.beust.jcommander.JCommander;
import com.beust.jcommander.Parameter;
import com.beust.jcommander.ParameterDescription;

import org.testng.CommandLineArgs;
import org.testng.TestNGException;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * The command line options of all the TestNG versions that this project supports.
 *
 * <p>Since 7.13.0, {@link CommandLineArgs} has no JCommander annotations, so JCommander cannot fill
 * it. JCommander fills this class instead, and {@link #toCommandLineArgs()} copies the values. Each
 * field has the name of the field to set in {@link CommandLineArgs}.
 *
 * <p>This class copies the option list of TestNG, so someone must maintain it: when a TestNG version
 * adds an option to {@link CommandLineArgs}, add it here too. <code>TestNGArgs7_9Test</code> fails
 * when an option is missing for a TestNG version that the build uses.
 */
class TestNGArgs {

  @Parameter
  private List<String> suiteFiles = new ArrayList<>();

  // TestNG 7.10.0 removed the next three options from CommandLineArgs. RemoteTestNG reads them here.
  @Parameter(names = "-debug", hidden = true)
  boolean debug;

  @Parameter(names = "-host", hidden = true)
  String host;

  @Parameter(names = "-port", hidden = true)
  Integer port;

  @Parameter(names = {"-log", "-verbose"})
  private Integer verbose;

  @Parameter(names = "-groups")
  private String groups;

  @Parameter(names = "-excludegroups")
  private String excludedGroups;

  @Parameter(names = "-d")
  private String outputDirectory;

  @Parameter(names = "-junit")
  private Boolean junit = false;

  @Parameter(names = "-mixed")
  private Boolean mixed = false;

  @Parameter(names = "-listener")
  private String listener;

  @Parameter(names = "-listenercomparator")
  private String listenerComparator;

  @Parameter(names = "-listenerfactory")
  private String listenerFactory;

  @Parameter(names = "-methodselectors")
  private String methodSelectors;

  @Parameter(names = "-objectfactory")
  private String objectFactory;

  @Parameter(names = "-parallel")
  private String parallelMode;

  @Parameter(names = "-configfailurepolicy")
  private String configFailurePolicy;

  @Parameter(names = "-threadcount")
  private Integer threadCount;

  @Parameter(names = "-dataproviderthreadcount")
  private Integer dataProviderThreadCount;

  @Parameter(names = "-suitename")
  private String suiteName;

  @Parameter(names = "-testname")
  private String testName;

  @Parameter(names = "-reporter")
  private String reporter;

  @Parameter(names = "-usedefaultlisteners")
  private String useDefaultListeners;

  @Parameter(names = "-skipfailedinvocationcounts")
  private Boolean skipFailedInvocationCounts = false;

  @Parameter(names = "-testclass")
  private String testClass;

  @Parameter(names = "-testpackages")
  private String testPackages;

  @Parameter(names = "-testnames")
  private String testNames;

  @Parameter(names = "-ignoreMissedTestNames")
  private Boolean ignoreMissedTestNames = false;

  @Parameter(names = "-testjar")
  private String testJar;

  @Parameter(names = "-xmlpathinjar")
  private String xmlPathInJar;

  @Parameter(names = {"-testrunfactory", "-testRunFactory"})
  private String testRunnerFactory;

  @Parameter(names = "-methods")
  private List<String> commandLineMethods = new ArrayList<>();

  @Parameter(names = "-suitethreadpoolsize")
  private Integer suiteThreadPoolSize;

  @Parameter(names = "-randomizesuites")
  private Boolean randomizeSuites = false;

  // The flag turns this off, so the default is true.
  @Parameter(names = "-alwaysrunlisteners")
  private Boolean alwaysRunListeners = true;

  @Parameter(names = "-threadpoolfactoryclass")
  private String threadPoolFactoryClass;

  @Parameter(names = "-dependencyinjectorfactory")
  private String dependencyInjectorFactoryClass;

  @Parameter(names = "-failwheneverythingskipped")
  private Boolean failIfAllTestsSkipped = false;

  @Parameter(names = "-spilistenerstoskip")
  private String spiListenersToSkip;

  @Parameter(names = "-overrideincludedmethods")
  private Boolean overrideIncludedMethods = false;

  @Parameter(names = "-includeAllDataDrivenTestsWhenSkipping")
  private Boolean includeAllDataDrivenTestsWhenSkipping = false;

  @Parameter(names = "-emptydataproviderbehavior")
  private String emptyDataProviderBehavior;

  @Parameter(names = "-propagateDataProviderFailureAsTestFailure")
  private Boolean propagateDataProviderFailureAsTestFailure = false;

  @Parameter(names = "-generateResultsPerSuite")
  private Boolean generateResultsPerSuite = false;

  @Parameter(names = "-shareThreadPoolForDataProviders")
  private Boolean shareThreadPoolForDataProviders = false;

  @Parameter(names = "-useGlobalThreadPool")
  private Boolean useGlobalThreadPool = false;

  @Parameter(names = "-master")
  private String master;

  @Parameter(names = "-slave")
  private String slave;

  private JCommander m_commander;

  private TestNGArgs() {}

  /** Parses the options of TestNG, and those of testng-remote into <code>remoteArgs</code>. */
  static TestNGArgs parse(RemoteArgs remoteArgs, String... args) {
    TestNGArgs result = new TestNGArgs();
    result.m_commander = new JCommander(new Object[] {result, remoteArgs});
    result.m_commander.parse(args);
    return result;
  }

  /**
   * Copies the options that the command line gives. The others keep the default value of the TestNG
   * version in use.
   *
   * @throws TestNGException if this TestNG version does not have one of the options
   */
  CommandLineArgs toCommandLineArgs() {
    CommandLineArgs result = new CommandLineArgs();
    result.suiteFiles = suiteFiles;
    for (ParameterDescription option : m_commander.getParameters()) {
      if (option.isAssigned() && option.getObject() == this && !isReadByRemoteTestNG(option)) {
        copy(option, result);
      }
    }
    return result;
  }

  private static boolean isReadByRemoteTestNG(ParameterDescription option) {
    String name = option.getParameterized().getName();
    return "debug".equals(name) || "host".equals(name) || "port".equals(name);
  }

  private static void copy(ParameterDescription option, CommandLineArgs target) {
    Object value = option.getParameterized().get(option.getObject());
    try {
      Field field = CommandLineArgs.class.getField(option.getParameterized().getName());
      field.set(target, field.getType().isEnum() ? toEnum(field.getType(), option, value) : value);
    } catch (NoSuchFieldException e) {
      throw new TestNGException(
          "This version of TestNG does not support the option " + option.getLongestName());
    } catch (IllegalAccessException e) {
      throw new TestNGException("Cannot set the option " + option.getLongestName(), e);
    }
  }

  private static Object toEnum(Class<?> type, ParameterDescription option, Object value) {
    for (Object constant : type.getEnumConstants()) {
      if (((Enum<?>) constant).name().equalsIgnoreCase(value.toString())) {
        return constant;
      }
    }
    throw new TestNGException("Invalid value for the option " + option.getLongestName() + ": " + value);
  }
}
