package nativerunner;

import org.testng.ISuiteListener;
import org.testng.ITestListener;

/** Not public, as the types of a consumer can be. */
interface RunnerEvents extends ISuiteListener, ITestListener {}
