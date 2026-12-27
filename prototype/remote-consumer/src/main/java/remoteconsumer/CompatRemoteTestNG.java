package remoteconsumer;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import org.testng.ITestRunnerFactory;
import org.testng.TestNG;
import org.testng.TestNGException;
import org.testng.compat.TestNGSetup;
import org.testng.remote.AbstractRemoteTestNG;
import org.testng.remote.strprotocol.MessageHub;

/**
 * Does the work of the adapters <code>remote6_5</code> to <code>remote7_9</code> with one class. The
 * core of testng-remote still parses the command line, opens the connection and ends the JVM.
 */
public class CompatRemoteTestNG extends AbstractRemoteTestNG {

  @Override
  protected void initialize() {
    Method initializeEverything;
    try {
      initializeEverything = TestNG.class.getMethod("initializeEverything");
    } catch (NoSuchMethodException e) {
      // before 6.12
      super.initialize();
      return;
    }
    try {
      initializeEverything.invoke(this);
    } catch (InvocationTargetException e) {
      throw e.getCause() instanceof RuntimeException
          ? (RuntimeException) e.getCause()
          : new TestNGException(e.getCause());
    } catch (IllegalAccessException e) {
      throw new IllegalStateException(e);
    }
  }

  @Override
  protected ITestRunnerFactory buildTestRunnerFactory() {
    return null;
  }

  @Override
  protected void installTestListener(MessageHub hub) {
    TestNGSetup.callBridgedListenersLast();
    TestNGSetup.of(this).addListener(new SendingListener(hub));
  }
}
