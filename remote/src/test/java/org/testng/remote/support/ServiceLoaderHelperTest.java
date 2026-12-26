package org.testng.remote.support;

import org.testng.Assert;
import org.testng.annotations.Test;
import org.testng.remote.IRemoteTestNG;
import org.testng.remote.RemoteTestNG;
import org.testng.shaded.osgi.framework.Version;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceConfigurationError;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

public class ServiceLoaderHelperTest {

  private static final String BROKEN = "no.such.Factory";

  // Creating the runner reports which factory won, then ends the JVM.
  public static class Low implements RemoteTestNGFactory {
    @Override
    public boolean accept(Version version) {
      return true;
    }

    @Override
    public IRemoteTestNG createRemoteTestNG() {
      System.out.println("picked " + getClass().getSimpleName());
      System.exit(0);
      return null;
    }

    @Override
    public int getOrder() {
      return 1;
    }
  }

  public static class High extends Low {
    @Override
    public int getOrder() {
      return 2;
    }
  }

  public static class ThrowsOnCreation extends Low {
    public ThrowsOnCreation() {
      throw new ServiceConfigurationError("expected by the test");
    }
  }

  public static class ThrowsOnOrder extends Low {
    @Override
    public int getOrder() {
      throw new IllegalStateException("expected by the test");
    }
  }

  public static class NotAFactory {
    public NotAFactory() {
      System.out.println("NotAFactory was created");
    }
  }

  // A broken provider makes ServiceLoader throw, so these reach the fallback scan.

  @Test
  public void fallbackScanPicksTheHighestOrder() throws Exception {
    assertPicked("High", List.of(Low.class.getName(), BROKEN, High.class.getName()));
  }

  @Test
  public void fallbackScanSkipsAMalformedServicesFile() throws Exception {
    assertPicked("High", List.of(BROKEN, High.class.getName()), List.of("not a class name"));
  }

  @Test
  public void fallbackScanSaysWhenAnAdapterFailedToLoad() throws Exception {
    String output = launch(List.of(BROKEN));
    Assert.assertTrue(output.contains("at least one failed to load"), output);
    Assert.assertTrue(output.contains("Caused by: java.lang.ClassNotFoundException"), output);
  }

  @Test
  public void fallbackScanSkipsAProviderThatThrowsAnError() throws Exception {
    assertPicked("High",
        List.of(BROKEN, ThrowsOnCreation.class.getName(), High.class.getName()));
  }

  @Test
  public void fallbackScanSkipsAProviderWhoseOrderThrows() throws Exception {
    assertPicked("High", List.of(BROKEN, ThrowsOnOrder.class.getName(), High.class.getName()));
  }

  @Test
  public void fallbackScanDoesNotCreateWhatIsNotAFactory() throws Exception {
    String output = launch(List.of(BROKEN, NotAFactory.class.getName(), High.class.getName()));
    Assert.assertTrue(output.contains("picked High"), output);
    Assert.assertFalse(output.contains("NotAFactory was created"), output);
  }

  @Test
  public void fallbackScanKeepsTheEntriesBeforeABadLine() throws Exception {
    String output = launch(List.of(High.class.getName(), "not a class name"));
    Assert.assertTrue(output.contains("picked High"), output);
    Assert.assertTrue(output.contains("using the entries read before the error"), output);
  }

  @SafeVarargs
  private static void assertPicked(String expected, List<String>... jars) throws Exception {
    String output = launch(jars);
    Assert.assertTrue(output.contains("picked " + expected), output);
  }

  // Launches RemoteTestNG with one jar per provider list, as an IDE would with -classpath.
  @SafeVarargs
  private static String launch(List<String>... jars) throws Exception {
    // The space checks that the scan copes with encoded URLs.
    Path dir = Files.createTempDirectory("with space");
    List<Path> created = new ArrayList<>();
    try {
      StringBuilder classPath = new StringBuilder(System.getProperty("surefire.test.class.path",
          System.getProperty("java.class.path")));
      for (List<String> providers : jars) {
        Path jar = dir.resolve("testng-remote-" + created.size() + ".jar");
        writeServices(jar, providers);
        created.add(jar);
        classPath.append(File.pathSeparator).append(jar);
      }
      Path log = dir.resolve("out.log");
      created.add(log);

      Process process = new ProcessBuilder(
          Path.of(System.getProperty("java.home"), "bin", "java").toString(),
          "-cp", classPath.toString(), RemoteTestNG.class.getName(), "-version", "7.9.0")
          .redirectErrorStream(true)
          .redirectOutput(log.toFile())
          .start();
      boolean exited = process.waitFor(60, TimeUnit.SECONDS);
      process.destroyForcibly();

      Assert.assertTrue(exited);
      return Files.readString(log);
    } finally {
      for (Path p : created) {
        Files.deleteIfExists(p);
      }
      Files.deleteIfExists(dir);
    }
  }

  private static void writeServices(Path jar, List<String> providers) throws IOException {
    try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
      out.putNextEntry(new JarEntry("META-INF/services/" + RemoteTestNGFactory.class.getName()));
      out.write(String.join("\n", providers).getBytes(StandardCharsets.UTF_8));
      out.closeEntry();
    }
  }
}
