package org.testng.remote.support;

import org.testng.Assert;
import org.testng.ITestRunnerFactory;
import org.testng.TestNG;
import org.testng.annotations.Test;
import org.testng.remote.RemoteTestNG;
import org.testng.remote.TestNGArgs;

import test.remote.sample.PassingSample;

import java.io.File;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

public class RemoteTestNG7_13Test extends RemoteTestNG7_9Test {

  @Override
  protected RemoteTestNG7_9 newRemote(ITestRunnerFactory factory) {
    return new RemoteTestNG7_13() {
      @Override
      protected ITestRunnerFactory buildTestRunnerFactory() {
        return factory;
      }
    };
  }

  // With `-version`, TestNG 8.0 can get this adapter, but it has no command line check.
  @Test
  public void theOlderAdapterConfiguresTestNG() {
    new RemoteTestNG7_9().configure(TestNGArgs.parse("-testclass", PassingSample.class.getName()));
  }

  // TestNG 9.0 removes this class. The new JVM gets a copy of TestNG that does not have it.
  @Test(timeOut = 60_000)
  public void runsWithoutTheClassCommandLineArgs() throws Exception {
    Path testng = Path.of(TestNG.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    Path directory = Files.createTempDirectory("testng");
    Path copy = directory.resolve(testng.getFileName());
    Path output = directory.resolve("output.log");
    Process process = null;
    try {
      Files.copy(testng, copy);
      try (FileSystem jar = FileSystems.newFileSystem(copy, (ClassLoader) null)) {
        Files.deleteIfExists(jar.getPath("org/testng/CommandLineArgs.class"));
      }
      String classPath = Arrays.stream(System.getProperty("java.class.path").split(File.pathSeparator))
          .map(entry -> Path.of(entry).equals(testng) ? copy.toString() : entry)
          .collect(Collectors.joining(File.pathSeparator));
      Assert.assertTrue(classPath.contains(copy.toString()), classPath);

      process = new ProcessBuilder(
          Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-cp", classPath,
          RemoteTestNG.class.getName(), "-protocol", "stdout", "-usedefaultlisteners", "false",
          "-testclass", PassingSample.class.getName())
          .redirectErrorStream(true)
          .redirectOutput(output.toFile())
          .start();

      Assert.assertTrue(process.waitFor(30, TimeUnit.SECONDS));
      String log = Files.readString(output);
      Assert.assertEquals(process.exitValue(), 0, log);
      Assert.assertTrue(log.contains("method:passes"), log);
      Assert.assertTrue(log.contains("passed:1"), log);
    } finally {
      if (process != null) {
        process.destroyForcibly();
        process.waitFor(5, TimeUnit.SECONDS);
      }
      for (Path path : Arrays.asList(output, copy, directory)) {
        Files.deleteIfExists(path);
      }
    }
  }
}
