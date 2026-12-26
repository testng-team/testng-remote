package org.testng.remote.support;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.Arrays;

import org.testng.Assert;
import org.testng.annotations.Test;
import org.testng.remote.TestNGArgs;

import com.beust.testng.reporters.SuiteHTMLReporter;

public class RemoteTestNG2_0ReportTest {

  @Test
  public void failedReportDoesNotStopTheOtherSuites() {
    RemoteTestNG2_0 remote = new RemoteTestNG2_0();
    remote.setProtocol("stdout");
    remote.dontExit(true);
    remote.configure(TestNGArgs.parse(new String[] {"first", "second"}));

    PrintStream err = System.err;
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    System.setErr(new PrintStream(output, true));
    try {
      remote.run();
    } finally {
      System.setErr(err);
    }

    Assert.assertEquals(SuiteHTMLReporter.SUITES, Arrays.asList("first", "second"));
    // Tester.groovy looks for this line.
    Assert.assertTrue(
        output.toString().contains("Failed to write the report of suite first"), output.toString());
  }
}
