package org.testng.remote;

import org.testng.Assert;
import org.testng.IReporter;
import org.testng.ISuite;
import org.testng.ITestNGListener;
import org.testng.ITestRunnerFactory;
import org.testng.annotations.Test;
import org.testng.remote.strprotocol.MessageHub;
import org.testng.xml.XmlSuite;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class AbstractRemoteTestNGTest {

  @Test(timeOut = 60_000)
  public void aCrashExitsWithNonZero() throws Exception {
    assertExits(1, Crash.class, "expected by the test");
  }

  @Test(timeOut = 60_000)
  public void anUnprintableCrashExitsWithNonZero() throws Exception {
    // the exception never prints, so look for the marker
    assertExits(1, UnprintableCrash.class, Crash.MARKER);
  }

  @Test(timeOut = 60_000)
  public void aReportFailureExitsWithZero() throws Exception {
    assertExits(0, ReportFailure.class, "report failed by the test");
  }

  private static void assertExits(int exitCode, Class<?> mainClass, String expectedOutput) throws Exception {
    File outputFile = Files.createTempFile("testng-remote", ".log").toFile();
    Process process = null;
    try {
      process = new ProcessBuilder(
          Paths.get(System.getProperty("java.home"), "bin", "java").toString(),
          "-cp", testClassPath(),
          mainClass.getName())
          .redirectErrorStream(true)
          .redirectOutput(outputFile)
          .start();
      boolean exited = process.waitFor(30, TimeUnit.SECONDS);
      if (!exited) {
        process.destroyForcibly();
        process.waitFor(5, TimeUnit.SECONDS);
      }
      String output = readOutput(outputFile);
      Assert.assertTrue(exited, "RemoteTestNG did not exit:\n" + output);
      Assert.assertEquals(process.exitValue(), exitCode, output);
      Assert.assertTrue(output.contains(expectedOutput), output);
    } finally {
      if (process != null) {
        process.destroyForcibly();
      }
      Files.deleteIfExists(outputFile.toPath());
    }
  }

  private static String testClassPath() {
    String path = System.getProperty("surefire.test.class.path");
    return path != null ? path : System.getProperty("java.class.path");
  }

  private static String readOutput(File file) throws IOException {
    return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
  }

  /** Runs a remote TestNG that crashes during initialization. */
  public static class Crash {
    static final String MARKER = "crashing in initialize";

    public static void main(String[] args) {
      run(new IllegalStateException("expected by the test"));
    }

    static void run(RuntimeException crash) {
      AbstractRemoteTestNG remote = new AbstractRemoteTestNG() {
        @Override
        protected void initialize() {
          System.out.println(MARKER);
          throw crash;
        }

        @Override
        protected ITestRunnerFactory buildTestRunnerFactory() {
          return null;
        }
      };
      remote.setProtocol("stdout");
      remote.run();
    }
  }

  /** Crashes with an exception that fails while being printed. */
  public static class UnprintableCrash {
    public static void main(String[] args) {
      Crash.run(new RuntimeException() {
        @Override
        public String toString() {
          throw new IllegalStateException("unprintable");
        }
      });
    }
  }

  /** Runs one passing test, then fails like TestNG 7.5 without the jquery webjar. */
  public static class ReportFailure {
    public static void main(String[] args) {
      AbstractRemoteTestNG remote = new AbstractRemoteTestNG() {
        @Override
        protected boolean canRun() {
          return true; // super.run() builds the suite from the test classes
        }

        @Override
        protected void installTestListener(MessageHub msh) {
        }

        @Override
        protected ITestRunnerFactory buildTestRunnerFactory() {
          return null;
        }
      };
      remote.setProtocol("stdout");
      remote.setUseDefaultListeners(false);
      remote.setTestClasses(new Class[] {Passing.class});
      remote.addListener((ITestNGListener) new IReporter() {
        @Override
        public void generateReport(List<XmlSuite> xmlSuites, List<ISuite> suites, String outputDirectory) {
          throw new AssertionError("report failed by the test");
        }
      });
      remote.run();
    }
  }

  public static class Passing {
    @Test
    public void passes() {
    }
  }
}
