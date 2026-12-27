package childonly;

import org.testng.ITestListener;

/** Public, but the class loader of the bridge cannot find it. */
public interface ChildEvents extends ITestListener {}
