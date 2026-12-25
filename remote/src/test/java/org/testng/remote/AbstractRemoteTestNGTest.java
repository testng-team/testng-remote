package org.testng.remote;

import org.testng.Assert;
import org.testng.ITestRunnerFactory;
import org.testng.annotations.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.concurrent.TimeUnit;

public class AbstractRemoteTestNGTest {

  @Test(timeOut = 60_000)
  public void aCrashExitsWithNonZero() throws Exception {
    File outputFile = Files.createTempFile("testng-remote", ".log").toFile();
    Process process = null;
    try {
      process = new ProcessBuilder(
          Paths.get(System.getProperty("java.home"), "bin", "java").toString(),
          "-cp", testClassPath(),
          Crash.class.getName())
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
      Assert.assertEquals(process.exitValue(), 1, output);
      Assert.assertTrue(output.contains("expected by the test"), output);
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
    public static void main(String[] args) {
      AbstractRemoteTestNG remote = new AbstractRemoteTestNG() {
        @Override
        protected void initialize() {
          throw new IllegalStateException("expected by the test");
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
}
