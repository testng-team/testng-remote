package test.remote.sample;

import org.testng.IClassListener;
import org.testng.IExecutorServiceFactory;
import org.testng.IInjectorFactory;
import org.testng.IInvokedMethodListener;
import org.testng.IReporter;
import org.testng.ISuite;
import org.testng.ITestListener;
import org.testng.ITestNGListener;
import org.testng.ITestNGListenerFactory;
import org.testng.ITestObjectFactory;
import org.testng.ITestRunnerFactory;
import org.testng.ListenerComparator;
import org.testng.TestRunner;
import org.testng.xml.XmlTest;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/** The classes that RemoteTestNG7_13ConfigureTest names on the command line. */
public class OptionValues {

  public static class Listener implements ITestListener {}

  public static class Reporter implements IReporter {}

  public static class ObjectFactory implements ITestObjectFactory {
    public static final List<String> CREATED = new ArrayList<>();

    @Override
    public <T> T newInstance(Class<T> type, Object... parameters) {
      CREATED.add(type.getName());
      return ITestObjectFactory.super.newInstance(type, parameters);
    }
  }

  public static class Comparator implements ListenerComparator {
    @Override
    public int compare(ITestNGListener left, ITestNGListener right) {
      return 0;
    }
  }

  public static class ListenerFactory implements ITestNGListenerFactory {
    @Override
    public ITestNGListener createListener(Class<? extends ITestNGListener> type) {
      return new Listener();
    }
  }

  public static class RunnerFactory implements ITestRunnerFactory {
    @Override
    public TestRunner newTestRunner(ISuite suite, XmlTest test,
        Collection<IInvokedMethodListener> listeners, List<IClassListener> classListeners) {
      throw new UnsupportedOperationException();
    }
  }

  public static class ExecutorFactory implements IExecutorServiceFactory {
    @Override
    public ExecutorService create(int corePoolSize, int maximumPoolSize, long keepAliveTime,
        TimeUnit unit, BlockingQueue<Runnable> workQueue, ThreadFactory threadFactory) {
      throw new UnsupportedOperationException();
    }
  }

  public static class InjectorFactory implements IInjectorFactory {}
}
