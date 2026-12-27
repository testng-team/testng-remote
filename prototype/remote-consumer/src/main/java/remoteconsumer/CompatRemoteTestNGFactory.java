package remoteconsumer;

import org.testng.compat.JvmListenerOrder;
import org.testng.remote.IRemoteTestNG;
import org.testng.remote.support.RemoteTestNGFactory;
import org.testng.shaded.osgi.framework.Version;

/** On the classpath, it takes the place of every adapter of testng-remote. */
public class CompatRemoteTestNGFactory implements RemoteTestNGFactory {

  static final String MESSAGE = "[CompatRemoteTestNGFactory] using the prototype";

  @Override
  public boolean accept(Version version) {
    return true;
  }

  @Override
  public IRemoteTestNG createRemoteTestNG() {
    System.out.println(MESSAGE);
    // The launcher owns this JVM, and has not used TestNG yet.
    JvmListenerOrder.callBridgedListenersLast();
    return new CompatRemoteTestNG();
  }

  @Override
  public int getOrder() {
    return Integer.MAX_VALUE;
  }
}
