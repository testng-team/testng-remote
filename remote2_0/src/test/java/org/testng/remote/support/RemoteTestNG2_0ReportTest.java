package org.testng.remote.support;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Paths;
import java.util.Arrays;

import org.testng.Assert;
import org.testng.annotations.Test;
import org.testng.remote.TestNGArgs;

import com.beust.testng.reporters.SuiteHTMLReporter;

public class RemoteTestNG2_0ReportTest {

  @Test
  public void failedReportDoesNotStopTheOtherSuites() {
    SuiteHTMLReporter.SUITES.clear();
    RemoteTestNG2_0 remote = create("first", "second");
    remote.dontExit(true);

    PrintStream err = System.err;
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    System.setErr(new PrintStream(output, true));
    try {
      remote.run();
    } finally {
      System.setErr(err);
    }

    Assert.assertEquals(SuiteHTMLReporter.SUITES, Arrays.asList("first", "second"),
        output.toString());
    // Tester.groovy looks for this line.
    Assert.assertTrue(
        output.toString().contains("Failed to write the report of suite first"), output.toString());
  }

  @Test
  public void failedReportKeepsTheExitCode() throws Exception {
    assertExitCode(0, "-Dstub.reporter.error=false", "first");
  }

  @Test
  public void otherFailureExitsWithOne() throws Exception {
    assertExitCode(1, "-Dstub.reporter.error=false", "unparsable");
  }

  @Test
  public void errorOfTheReporterConstructorExitsWithOne() throws Exception {
    assertExitCode(1, "-Dstub.reporter.error=true", "first");
  }

  /** Runs the suite in another JVM, the only way to see its exit code. */
  public static void main(String[] args) {
    create(args).run();
  }

  private static RemoteTestNG2_0 create(String... suites) {
    RemoteTestNG2_0 remote = new RemoteTestNG2_0();
    remote.setProtocol("stdout");
    remote.configure(TestNGArgs.parse(suites));
    return remote;
  }

  private static void assertExitCode(int expected, String property, String suite) throws Exception {
    Process process = new ProcessBuilder(
        Paths.get(System.getProperty("java.home"), "bin", "java").toString(),
        "-cp", System.getProperty("java.class.path"),
        property, RemoteTestNG2_0ReportTest.class.getName(), suite)
        .redirectErrorStream(true)
        .start();
    String output = new String(process.getInputStream().readAllBytes());
    Assert.assertEquals(process.waitFor(), expected, output);
  }
}
