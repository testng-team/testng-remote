package org.testng.remote.support;

import org.testng.EmptyDataProviderBehavior;
import org.testng.IExecutorServiceFactory;
import org.testng.IInjectorFactory;
import org.testng.ITestNGListener;
import org.testng.ITestNGListenerFactory;
import org.testng.ITestObjectFactory;
import org.testng.ITestRunnerFactory;
import org.testng.ListenerComparator;
import org.testng.TestNGException;
import org.testng.remote.TestNGArgs;
import org.testng.xml.XmlPackage;
import org.testng.xml.XmlSuite;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Runs TestNG 7.13 and later.
 *
 * <p>TestNG 9.0 removes <code>CommandLineArgs</code> and <code>TestNG.configure(CommandLineArgs)
 * </code>. So this class calls the public setters of <code>TestNG</code>, with the same values.
 */
public class RemoteTestNG7_13 extends RemoteTestNG7_9 {

  // TestNG removed them before 7.13.
  private static final List<String> REMOVED_OPTIONS = Arrays.asList("-junit", "-master", "-slave");

  @Override
  public void configure(TestNGArgs args) {
    for (String option : REMOVED_OPTIONS) {
      if (args.isGiven(option)) {
        throw TestNGArgs.unsupported(option);
      }
    }
    configureTheRun(args);
    configureTheFactories(args);
    configureTheSelection(args);
    configureTheListeners(args);
    configureTheObjectFactory(args);
    checkThatSomethingIsSelected(args);
  }

  private void configureTheRun(TestNGArgs args) {
    shouldUseGlobalThreadPool(args.useGlobalThreadPool);
    shareThreadPoolForDataProviders(args.shareThreadPoolForDataProviders);
    if (args.propagateDataProviderFailureAsTestFailure) {
      propagateDataProviderFailureAsTestFailure();
    }
    setReportAllDataDrivenTestsAsSkipped(args.includeAllDataDrivenTestsWhenSkipping);
    if (args.emptyDataProviderBehavior != null) {
      setEmptyDataProviderBehavior(TestNGArgs.toEnum(EmptyDataProviderBehavior.class,
          "-emptydataproviderbehavior", args.emptyDataProviderBehavior));
    }
    setGenerateResultsPerSuite(args.generateResultsPerSuite);
    ifGiven(args.verbose, this::setVerbose);
    ifGiven(args.outputDirectory, this::setOutputDirectory);
    // Null keeps the value of each suite file. The default of TestNG, false, replaces it.
    setSkipFailedInvocationCounts(args.isGiven("-skipfailedinvocationcounts") ? true : null);
    toggleFailureIfAllTestsWereSkipped(args.failIfAllTestsSkipped);
    if (args.parallelMode != null) {
      setParallel(TestNGArgs.toEnum(XmlSuite.ParallelMode.class, "-parallel", args.parallelMode));
    }
    if (args.configFailurePolicy != null) {
      setConfigFailurePolicy(XmlSuite.FailurePolicy.getValidPolicy(args.configFailurePolicy));
    }
    ifGiven(args.threadCount, this::setThreadCount);
    ifGiven(args.dataProviderThreadCount, this::setDataProviderThreadCount);
    ifGiven(args.suiteThreadPoolSize, this::setSuiteThreadPoolSize);
    setRandomizeSuites(args.randomizeSuites);
    alwaysRunListeners(args.alwaysRunListeners);
  }

  private void configureTheFactories(TestNGArgs args) {
    ifGiven(findUsable(args.listenerFactory, ITestNGListenerFactory.class),
        this::setListenerFactoryClass);
    ifGiven(findUsable(args.listenerComparator, ListenerComparator.class),
        this::setListenerComparatorClass);
    ifGiven(findUsable(args.dependencyInjectorFactoryClass, IInjectorFactory.class),
        this::setInjectorFactoryClass);
    ifGiven(findUsable(args.threadPoolFactoryClass, IExecutorServiceFactory.class),
        this::setExecutorServiceFactoryClass);
  }

  private void configureTheSelection(TestNGArgs args) {
    if (args.testClass != null) {
      setTestClasses(ClassNames.splitNames(args.testClass).stream()
          .map(ClassNames::load).toArray(Class[]::new));
    }
    if (args.testPackages != null) {
      setTestPackages(ClassNames.splitNames(args.testPackages).stream()
          .map(XmlPackage::new).collect(Collectors.toList()));
    }
    if (args.testNames != null) {
      setTestNames(ClassNames.splitNames(args.testNames));
      setIgnoreMissedTestNames(args.ignoreMissedTestNames);
    }
    setGroups(args.groups);
    setExcludedGroups(args.excludedGroups);
    setOverrideIncludedMethods(args.overrideIncludedMethods);
    ifGiven(args.testJar, this::setTestJar);
    ifGiven(args.xmlPathInJar, this::setXmlPathInJar);
    ifGiven(args.suiteName, this::setDefaultSuiteName);
    ifGiven(args.testName, this::setDefaultTestName);
    setCommandLineMethods(args.commandLineMethods);
    setTestSuites(args.suiteFiles);
    if (args.methodSelectors != null) {
      ClassNames.split(args.methodSelectors, ",").forEach(this::addMethodSelector);
    }
  }

  private void addMethodSelector(String selector) {
    List<String> parts = ClassNames.split(selector, ":");
    try {
      if (parts.size() == 2) {
        addMethodSelector(parts.get(0), Integer.parseInt(parts.get(1)));
        return;
      }
    } catch (NumberFormatException e) {
      // reported below
    }
    System.err.println("Method selector value was not in the format org.example.Selector:4");
  }

  private void configureTheListeners(TestNGArgs args) {
    // The option takes a value, as in "-usedefaultlisteners false".
    ifGiven(args.useDefaultListeners, value -> setUseDefaultListeners("true".equalsIgnoreCase(value)));
    if (args.spiListenersToSkip != null) {
      setListenersToSkipFromBeingWiredInViaServiceLoaders(
          ClassNames.splitNames(args.spiListenersToSkip).toArray(new String[0]));
    }
    if (args.listener != null) {
      List<Class<? extends ITestNGListener>> classes = new ArrayList<>();
      for (String name : ClassNames.split(args.listener, args.listener.contains(",") ? "," : ";")) {
        Class<?> clazz = ClassNames.load(name);
        if (ITestNGListener.class.isAssignableFrom(clazz)) {
          classes.add(clazz.asSubclass(ITestNGListener.class));
        }
      }
      setListenerClasses(classes);
    }
  }

  // As in TestNG, this comes last: -objectfactory creates the reporter, but not the other factories.
  private void configureTheObjectFactory(TestNGArgs args) {
    if (args.objectFactory != null) {
      setObjectFactory(ClassNames.<ITestObjectFactory>load(args.objectFactory));
    }
    if (args.testRunnerFactory != null) {
      setTestRunnerFactoryClass(ClassNames.<ITestRunnerFactory>load(args.testRunnerFactory));
    }
    addReporter(args.reporter);
  }

  // The same rules as TestNG.validateCommandLineParameters, which TestNG 8.0 removed.
  private static void checkThatSomethingIsSelected(TestNGArgs args) {
    boolean hasSuiteOrClass = !args.suiteFiles.isEmpty()
        || args.testJar != null
        || namesAny(args.testClass)
        || namesAny(args.testPackages);
    if (!hasSuiteOrClass && args.commandLineMethods.isEmpty()) {
      throw new TestNGException(
          "You need to specify at least one testng.xml, one class or one method");
    }
    if (!hasSuiteOrClass && (args.groups != null || args.excludedGroups != null)) {
      throw new TestNGException("Groups option should be used with testclass option");
    }
  }

  private static boolean namesAny(String value) {
    return value != null && !ClassNames.splitNames(value).isEmpty();
  }

  private static <T> void ifGiven(T value, Consumer<T> setter) {
    if (value != null) {
      setter.accept(value);
    }
  }

  // As TestNG does, ignores a class that is missing or has another type.
  private static <T> Class<? extends T> findUsable(String name, Class<T> type) {
    Class<?> clazz = name == null ? null : ClassNames.find(name);
    return clazz != null && type.isAssignableFrom(clazz) ? clazz.asSubclass(type) : null;
  }
}
