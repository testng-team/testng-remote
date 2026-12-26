package org.testng.remote.support;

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

    remote.run();

    Assert.assertEquals(SuiteHTMLReporter.SUITES, Arrays.asList("first", "second"));
  }
}
