package org.testng.remote;

import com.beust.jcommander.JCommander;
import com.beust.jcommander.Parameter;
import com.beust.jcommander.ParameterDescription;
import com.beust.jcommander.ParameterException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The command line options of all the TestNG versions that this project supports.
 *
 * <p>Since 7.13.0, <code>org.testng.CommandLineArgs</code> has no JCommander annotations, and TestNG
 * 9.0 removes the class. So JCommander fills this class instead, and each adapter configures TestNG
 * from it. This class must not name <code>CommandLineArgs</code> or <code>TestNGException</code>:
 * JCommander reads its members by reflection, which fails when a type is missing.
 *
 * <p>Each field has the name of the field of <code>CommandLineArgs</code>, for {@link
 * CommandLineArgsFactory}.
 *
 * <p>This class copies the option list of TestNG, so someone must maintain it: when a TestNG version
 * adds an option, add it here too, and in the adapter for that version. <code>TestNGArgs7_9Test</code>
 * and <code>RemoteTestNG7_13ConfigureTest</code> fail when an option is missing for a TestNG version
 * that the build uses.
 */
public class TestNGArgs {

  @Parameter
  public List<String> suiteFiles = new ArrayList<>();

  // TestNG 7.10.0 removed the next three options from CommandLineArgs. RemoteTestNG reads them here.
  @Parameter(names = "-debug", hidden = true)
  public boolean debug;

  @Parameter(names = "-host", hidden = true)
  public String host;

  @Parameter(names = "-port", hidden = true)
  public Integer port;

  @Parameter(names = {"-log", "-verbose"})
  public Integer verbose;

  @Parameter(names = "-groups")
  public String groups;

  @Parameter(names = "-excludegroups")
  public String excludedGroups;

  @Parameter(names = "-d")
  public String outputDirectory;

  @Parameter(names = "-junit")
  public Boolean junit = false;

  @Parameter(names = "-mixed")
  public Boolean mixed = false;

  @Parameter(names = "-listener")
  public String listener;

  @Parameter(names = "-listenercomparator")
  public String listenerComparator;

  @Parameter(names = "-listenerfactory")
  public String listenerFactory;

  @Parameter(names = "-methodselectors")
  public String methodSelectors;

  @Parameter(names = "-objectfactory")
  public String objectFactory;

  @Parameter(names = "-parallel")
  public String parallelMode;

  @Parameter(names = "-configfailurepolicy")
  public String configFailurePolicy;

  @Parameter(names = "-threadcount")
  public Integer threadCount;

  @Parameter(names = "-dataproviderthreadcount")
  public Integer dataProviderThreadCount;

  @Parameter(names = "-suitename")
  public String suiteName;

  @Parameter(names = "-testname")
  public String testName;

  @Parameter(names = "-reporter")
  public String reporter;

  @Parameter(names = "-usedefaultlisteners")
  public String useDefaultListeners;

  @Parameter(names = "-skipfailedinvocationcounts")
  public Boolean skipFailedInvocationCounts = false;

  @Parameter(names = "-testclass")
  public String testClass;

  @Parameter(names = "-testpackages")
  public String testPackages;

  @Parameter(names = "-testnames")
  public String testNames;

  @Parameter(names = "-ignoreMissedTestNames")
  public Boolean ignoreMissedTestNames = false;

  @Parameter(names = "-testjar")
  public String testJar;

  @Parameter(names = "-xmlpathinjar")
  public String xmlPathInJar;

  @Parameter(names = {"-testrunfactory", "-testRunFactory"})
  public String testRunnerFactory;

  @Parameter(names = "-methods")
  public List<String> commandLineMethods = new ArrayList<>();

  @Parameter(names = "-suitethreadpoolsize")
  public Integer suiteThreadPoolSize;

  @Parameter(names = "-randomizesuites")
  public Boolean randomizeSuites = false;

  // The flag turns this off, so the default is true.
  @Parameter(names = "-alwaysrunlisteners")
  public Boolean alwaysRunListeners = true;

  @Parameter(names = "-threadpoolfactoryclass")
  public String threadPoolFactoryClass;

  @Parameter(names = "-dependencyinjectorfactory")
  public String dependencyInjectorFactoryClass;

  @Parameter(names = "-failwheneverythingskipped")
  public Boolean failIfAllTestsSkipped = false;

  @Parameter(names = "-spilistenerstoskip")
  public String spiListenersToSkip;

  @Parameter(names = "-overrideincludedmethods")
  public Boolean overrideIncludedMethods = false;

  @Parameter(names = "-includeAllDataDrivenTestsWhenSkipping")
  public Boolean includeAllDataDrivenTestsWhenSkipping = false;

  @Parameter(names = "-emptydataproviderbehavior")
  public String emptyDataProviderBehavior;

  @Parameter(names = "-propagateDataProviderFailureAsTestFailure")
  public Boolean propagateDataProviderFailureAsTestFailure = false;

  @Parameter(names = "-generateResultsPerSuite")
  public Boolean generateResultsPerSuite = false;

  @Parameter(names = "-shareThreadPoolForDataProviders")
  public Boolean shareThreadPoolForDataProviders = false;

  @Parameter(names = "-useGlobalThreadPool")
  public Boolean useGlobalThreadPool = false;

  @Parameter(names = "-master")
  public String master;

  @Parameter(names = "-slave")
  public String slave;

  private JCommander m_commander;

  private TestNGArgs() {}

  /**
   * Parses the options of TestNG, to pass them to {@link IRemoteTestNG#configure(TestNGArgs)}.
   *
   * <p>The options of testng-remote, such as <code>-serport</code>, are not options of TestNG. Use the
   * setters of {@link IRemoteTestNG} for them.
   *
   * <p>Do not change the fields of the result: an adapter also needs to know which options the command
   * line gives, and only this method records that.
   *
   * @throws org.testng.TestNGException if TestNG has no such option, or if a value is missing or wrong
   */
  public static TestNGArgs parse(String... args) {
    TestNGArgs result = new TestNGArgs();
    result.m_commander = new JCommander(result);
    try {
      result.m_commander.parse(args);
    } catch (ParameterException e) {
      throw TestNGErrors.create(e.getMessage(), e);
    }
    return result;
  }

  /** Parses the options of TestNG, and those of testng-remote into <code>remoteArgs</code>. */
  static TestNGArgs parse(RemoteArgs remoteArgs, String... args) {
    TestNGArgs result = new TestNGArgs();
    result.m_commander = new JCommander(new Object[] {result, remoteArgs});
    result.m_commander.parse(args);
    return result;
  }

  /**
   * Tells whether the command line gives an option.
   *
   * @param option one of the names of the option, such as <code>-groups</code>
   */
  public boolean isGiven(String option) {
    for (ParameterDescription description : givenOptions()) {
      if (Arrays.asList(description.getParameter().names()).contains(option)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Checks that the command line gives no other option of TestNG than these ones. <code>-debug</code>,
   * <code>-host</code> and <code>-port</code> are always allowed, because testng-remote reads them.
   *
   * @throws org.testng.TestNGException if it gives another one
   */
  public void allowOnly(String... options) {
    Set<String> allowed = new HashSet<>(Arrays.asList("-debug", "-host", "-port"));
    allowed.addAll(Arrays.asList(options));
    for (ParameterDescription option : givenOptions()) {
      String[] names = option.getParameter().names();
      // the suite files have no name
      if (names.length > 0 && Collections.disjoint(allowed, Arrays.asList(names))) {
        throw unsupported(option.getLongestName());
      }
    }
  }

  /** Returns the options of TestNG that the command line gives. */
  List<ParameterDescription> givenOptions() {
    List<ParameterDescription> result = new ArrayList<>();
    for (ParameterDescription option : m_commander.getParameters()) {
      if (option.isAssigned() && option.getObject() == this) {
        result.add(option);
      }
    }
    return result;
  }

  /**
   * Converts the value of an option, whatever its case.
   *
   * @throws org.testng.TestNGException if the type has no such constant
   */
  public static <E> E toEnum(Class<E> type, String option, String value) {
    for (E constant : type.getEnumConstants()) {
      if (((Enum<?>) constant).name().equalsIgnoreCase(value)) {
        return constant;
      }
    }
    throw TestNGErrors.create("Invalid value for the option " + option + ": " + value);
  }

  /** Returns the error for an option that the TestNG version in use does not have. */
  public static RuntimeException unsupported(String option) {
    return TestNGErrors.create("This version of TestNG does not support the option " + option);
  }
}
