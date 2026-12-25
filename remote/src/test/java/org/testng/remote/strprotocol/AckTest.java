package org.testng.remote.strprotocol;

import java.io.BufferedReader;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.ObjectInputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntSupplier;

import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

public class AckTest {
  private static final long TIMEOUT_MILLIS = 10_000;

  @DataProvider
  public Object[][] protocols() {
    return new Object[][] {
      {"json"},
      {"serialized"},
      {"string"},
    };
  }

  @Test(dataProvider = "protocols")
  public void ackRecordedBeforeWaitDoesNotBlockSender(String protocol) throws Exception {
    ServerSocket server = new ServerSocket(0);
    server.setSoTimeout((int) TIMEOUT_MILLIS);
    CountDownLatch ackSent = new CountDownLatch(1);
    CountDownLatch releaseServer = new CountDownLatch(1);
    AtomicReference<Throwable> serverError = new AtomicReference<>();
    Thread serverThread = new Thread(() -> {
      try (Socket socket = server.accept()) {
        if ("serialized".equals(protocol)) {
          new ObjectInputStream(socket.getInputStream()).readObject();
        } else {
          new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))
              .readLine();
        }
        PrintWriter out = new PrintWriter(
            new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
        out.println(MessageHelper.ACK_MSG);
        ackSent.countDown();
        releaseServer.await(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
      } catch (Throwable t) {
        serverError.set(t);
      }
    });
    serverThread.setDaemon(true);
    serverThread.start();

    BaseMessageSender sender = createSender(protocol, server.getLocalPort());
    try {
      runWithinTimeout("sender blocked on an ACK that arrived before waitForAck",
          () -> {
            sender.connect();
            try {
              int ackCount = sender.getAckCount();
              sender.m_outStream = new FilterOutputStream(sender.m_outStream) {
                @Override
                public void flush() throws IOException {
                  super.flush();
                  awaitAckRecorded(ackCount, sender::getAckCount, ackSent);
                }
              };
              sender.sendMessage(new GenericMessage());
            } finally {
              sender.shutDown();
            }
          });
    } finally {
      releaseServer.countDown();
      serverThread.join(TIMEOUT_MILLIS);
      server.close();
    }
    if (serverError.get() != null) {
      throw new AssertionError("server failed", serverError.get());
    }
  }

  @Test
  public void stopReleasesAckWaiter() throws Exception {
    ServerSocket server = new ServerSocket(0);
    server.setSoTimeout((int) TIMEOUT_MILLIS);
    CountDownLatch releaseServer = new CountDownLatch(1);
    AtomicReference<Throwable> serverError = new AtomicReference<>();
    Thread serverThread = new Thread(() -> {
      try (Socket socket = server.accept()) {
        new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))
            .readLine();
        PrintWriter out = new PrintWriter(
            new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
        out.println(MessageHelper.STOP_MSG);
        releaseServer.await(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
      } catch (Throwable t) {
        serverError.set(t);
      }
    });
    serverThread.setDaemon(true);
    serverThread.start();

    IMessageSender sender = new StringMessageSender("localhost", server.getLocalPort(), true);
    try {
      runWithinTimeout("sender still waiting for ACK after STOP",
          () -> {
            sender.connect();
            try {
              sender.sendMessage(new GenericMessage());
            } finally {
              sender.shutDown();
            }
          });
    } finally {
      releaseServer.countDown();
      serverThread.join(TIMEOUT_MILLIS);
      server.close();
    }
    if (serverError.get() != null) {
      throw new AssertionError("server failed", serverError.get());
    }
  }

  @Test
  public void closedConnectionReleasesAckWaiter() throws Exception {
    ServerSocket server = new ServerSocket(0);
    server.setSoTimeout((int) TIMEOUT_MILLIS);
    AtomicReference<Throwable> serverError = new AtomicReference<>();
    Thread serverThread = new Thread(() -> {
      try (Socket socket = server.accept()) {
        new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))
            .readLine();
      } catch (Throwable t) {
        serverError.set(t);
      }
    });
    serverThread.setDaemon(true);
    serverThread.start();

    IMessageSender sender = new StringMessageSender("localhost", server.getLocalPort(), true);
    try {
      runWithinTimeout("sender still waiting for ACK after the reader ended",
          () -> {
            sender.connect();
            try {
              sender.sendMessage(new GenericMessage());
            } finally {
              sender.shutDown();
            }
          });
    } finally {
      serverThread.join(TIMEOUT_MILLIS);
      server.close();
    }
    if (serverError.get() != null) {
      throw new AssertionError("server failed", serverError.get());
    }
  }

  @Test
  public void spuriousWakeupDoesNotReleaseAckWaiter() throws Exception {
    ServerSocket server = new ServerSocket(0);
    server.setSoTimeout((int) TIMEOUT_MILLIS);
    CountDownLatch accepted = new CountDownLatch(1);
    CountDownLatch stop = new CountDownLatch(1);
    CountDownLatch releaseServer = new CountDownLatch(1);
    AtomicReference<Throwable> serverError = new AtomicReference<>();
    Thread serverThread = new Thread(() -> {
      try (Socket socket = server.accept()) {
        PrintWriter out = new PrintWriter(
            new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
        accepted.countDown();
        stop.await(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        out.println(MessageHelper.STOP_MSG);
        releaseServer.await(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
      } catch (Throwable t) {
        serverError.set(t);
      }
    });
    serverThread.setDaemon(true);
    serverThread.start();

    AckWaitProbe sender = new AckWaitProbe(server.getLocalPort());
    try {
      sender.connect();
      Assert.assertTrue(accepted.await(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS));
      int ackCount = sender.ackCount();
      AtomicReference<Throwable> waiterError = new AtomicReference<>();
      Thread waiter = new Thread(() -> {
        try {
          sender.awaitAck(ackCount);
        } catch (Throwable t) {
          waiterError.set(t);
        }
      });
      waiter.setDaemon(true);
      waiter.start();
      awaitWaiting(waiter);

      sender.notifyWaiters();
      Thread.sleep(100);
      Assert.assertTrue(waiter.isAlive(), "spurious wakeup ended waitForAck");

      stop.countDown();
      waiter.join(TIMEOUT_MILLIS);
      Assert.assertFalse(waiter.isAlive(), "STOP did not release waitForAck");
      if (waiterError.get() != null) {
        throw new AssertionError("waiter failed", waiterError.get());
      }
    } finally {
      stop.countDown();
      releaseServer.countDown();
      sender.shutDown();
      serverThread.join(TIMEOUT_MILLIS);
      server.close();
    }
    if (serverError.get() != null) {
      throw new AssertionError("server failed", serverError.get());
    }
  }

  private static BaseMessageSender createSender(String protocol, int port) {
    switch (protocol) {
      case "json":
        return new JsonMessageSender("localhost", port, true);
      case "serialized":
        return new SerializedMessageSender("localhost", port, true);
      default:
        return new StringMessageSender("localhost", port, true);
    }
  }

  private static void awaitAckRecorded(int ackCount, IntSupplier currentAckCount,
      CountDownLatch ackSent) {
    try {
      long timeout = TIMEOUT_MILLIS / 2;
      Assert.assertTrue(ackSent.await(timeout, TimeUnit.MILLISECONDS));
      long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeout);
      while (currentAckCount.getAsInt() == ackCount && System.nanoTime() < deadline) {
        Thread.sleep(1);
      }
      Assert.assertNotEquals(currentAckCount.getAsInt(), ackCount, "ACK was not recorded");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  private static void awaitWaiting(Thread thread) throws InterruptedException {
    long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(TIMEOUT_MILLIS);
    while (thread.getState() != Thread.State.WAITING && System.nanoTime() < deadline) {
      Thread.sleep(1);
    }
    Assert.assertEquals(thread.getState(), Thread.State.WAITING);
  }

  private static void runWithinTimeout(String failureMessage, ThrowingRunnable action)
      throws Exception {
    AtomicReference<Throwable> error = new AtomicReference<>();
    Thread thread = new Thread(() -> {
      try {
        action.run();
      } catch (Throwable t) {
        error.set(t);
      }
    });
    thread.setDaemon(true);
    thread.start();
    thread.join(TIMEOUT_MILLIS);
    Assert.assertFalse(thread.isAlive(), failureMessage);
    if (error.get() != null) {
      throw new AssertionError(failureMessage, error.get());
    }
  }

  private interface ThrowingRunnable {
    void run() throws Exception;
  }

  private static class AckWaitProbe extends StringMessageSender {
    AckWaitProbe(int port) {
      super("localhost", port, true);
    }

    int ackCount() {
      return getAckCount();
    }

    void awaitAck(int ackCount) {
      waitForAck(ackCount);
    }

    void notifyWaiters() {
      synchronized (m_ackLock) {
        m_ackLock.notifyAll();
      }
    }
  }
}
