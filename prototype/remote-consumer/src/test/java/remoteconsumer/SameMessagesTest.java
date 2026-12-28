package remoteconsumer;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/**
 * Runs the launcher of testng-remote twice with each TestNG version: with its own adapter, and with
 * the one of this module. The client must receive the same messages.
 */
public class SameMessagesTest {

  private static final File COMPAT = new File(System.getProperty("compat.target"));
  private static final int TIMEOUT_SECONDS = 120;

  /**
   * One version for each adapter from 6.5 to 7.13. TestNG 7.0.0 is not here, because its adapter sends
   * some messages twice, nor 7.8.0, because its adapter sends the result before the listeners of the
   * user change it.
   */
  @DataProvider
  public Object[][] versions() {
    List<Object[]> result = new ArrayList<>();
    for (String version
        : new String[] {"6.5.1", "6.8.21", "6.9.7", "6.9.10", "6.10", "6.14.3", "7.5.1", "7.9.0",
          "7.10.2", "7.13.0", "8.0"}) {
      // Only the profile testng8 has it.
      if (!version.equals("8.0") || testNGJar(version).exists()) {
        result.add(new Object[] {version});
      }
    }
    return result.toArray(new Object[0][]);
  }

  @Test(dataProvider = "versions")
  public void clientReceivesTheSameMessages(String version) throws Exception {
    List<String> expected = receive(version, false);

    // the start and the end of the suite and of both tests, and more
    Assert.assertTrue(expected.size() > 15, expected.toString());
    Assert.assertEquals(receive(version, true), expected);
  }

  /** Each read of the socket is fast here, so a time limit for each read would not stop it. */
  @Test(timeOut = 30_000)
  public void endlessMessagesAreStopped() throws Exception {
    File log = File.createTempFile("endless-", ".log", COMPAT);
    try {
      exchange(log, 3, port -> Arrays.asList(
          "-cp", System.getProperty("test.classes"),
          EndlessSender.class.getName(), String.valueOf(port)));
    } catch (AssertionError e) {
      Assert.assertTrue(e.getMessage().startsWith("still running after 3 s"), e.getMessage());
      Assert.assertTrue(e.getMessage().contains(EndlessSender.MESSAGE), e.getMessage());
      return;
    }
    Assert.fail("no error");
  }

  private static File testNGJar(String version) {
    return new File(COMPAT, "testng-jars/testng-" + version + ".jar");
  }

  private static List<String> receive(String version, boolean withCompat) throws Exception {
    List<String> classpath = new ArrayList<>();
    if (withCompat) {
      classpath.add(System.getProperty("classes"));
      classpath.add(new File(COMPAT, "classes").getPath());
    }
    classpath.add(System.getProperty("dist.jar"));
    // the samples
    classpath.add(new File(COMPAT, "test-classes").getPath());
    classpath.add(testNGJar(version).getPath());
    for (File jar : new File(COMPAT, "support-jars").listFiles()) {
      classpath.add(jar.getPath());
    }

    File log = File.createTempFile("run-" + version + "-", ".log", COMPAT);
    List<String> result = exchange(log, TIMEOUT_SECONDS, port -> Arrays.asList(
        "-Dtestng.dtd.http=true",
        "-cp", String.join(File.pathSeparator, classpath),
        "org.testng.remote.RemoteTestNG",
        "-protocol", "json",
        "-serport", String.valueOf(port),
        "-d", new File(COMPAT, "remote-output").getPath(),
        new File(COMPAT, "test-classes/all-samples.xml").getPath()));
    String output = read(log);
    Assert.assertEquals(output.contains(CompatRemoteTestNGFactory.MESSAGE), withCompat, output);
    return result;
  }

  /**
   * Starts Java with the arguments for a port, and returns the lines that it sends there. The time
   * limit is for everything, from the start to the last line.
   */
  private static List<String> exchange(
      File log, int timeoutSeconds, IntFunction<List<String>> arguments) throws Exception {
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds);
    try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getByName("localhost"))) {
      List<String> command = new ArrayList<>();
      command.add(System.getProperty("java.home") + "/bin/java");
      command.addAll(arguments.apply(server.getLocalPort()));
      Process process =
          new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log).start();
      // The end of the process, or the end of the server, ends this thread too.
      FutureTask<List<String>> lines = new FutureTask<>(() -> readLines(server));
      Thread reader = new Thread(lines, "reader of " + log.getName());
      reader.setDaemon(true);
      reader.start();
      try {
        if (!process.waitFor(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)) {
          throw new AssertionError("still running after " + timeoutSeconds + " s: " + read(log));
        }
        Assert.assertEquals(process.exitValue(), 0, "exit code, with the log: " + read(log));
        return lines.get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
      } catch (ExecutionException | TimeoutException e) {
        throw new AssertionError("cannot read the messages, with the log: " + read(log), e);
      } finally {
        process.destroyForcibly();
      }
    }
  }

  private static List<String> readLines(ServerSocket server) throws IOException {
    try (Socket socket = server.accept();
        BufferedReader reader = new BufferedReader(
            new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
      return reader.lines().map(SameMessagesTest::withoutWhatVaries).collect(Collectors.toList());
    }
  }

  private static String read(File log) throws IOException {
    return new String(Files.readAllBytes(log.toPath()), StandardCharsets.UTF_8);
  }

  /** Drops the times, the identity of the objects, and all but the first line of the stack traces. */
  private static String withoutWhatVaries(String json) {
    return json
        .replaceAll("(\"(?:start|end)Millis\":)\\d+", "$10")
        .replaceAll("@[0-9a-f]+", "@")
        .replaceAll("(\"stackTrace\":\"[^\\\\\"]*+)[^\"]*+\"", "$1\"");
  }
}
