package org.testng.remote.strprotocol;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.ServerSocket;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/** Test threads may still report results while the run shuts the sender down. */
public class ShutdownSenderTest {

  @DataProvider
  public Object[][] protocols() {
    return new Object[][] {{"object"}, {"json"}, {"string"}};
  }

  @Test(dataProvider = "protocols")
  public void sendAfterShutDownDropsTheMessage(String protocol) throws Exception {
    try (ServerSocket server = new ServerSocket(0)) {
      BaseMessageSender sender = connect(protocol, server.getLocalPort());
      sender.shutDown();

      sender.sendMessage(new GenericMessage());
    }
  }

  @Test(dataProvider = "protocols", timeOut = 30_000)
  public void senderWaitingForTheStreamDropsTheMessage(String protocol) throws Exception {
    try (ServerSocket server = new ServerSocket(0)) {
      BaseMessageSender sender = connect(protocol, server.getLocalPort());
      FutureTask<Void> send = new FutureTask<>(() -> {
        sender.sendMessage(new GenericMessage());
        return null;
      });
      Thread thread = new Thread(send);

      synchronized (sender.m_outStream) {
        thread.start();
        while (thread.getState() != Thread.State.BLOCKED) {
          Assert.assertFalse(send.isDone(), "the send did not wait for the stream");
          Thread.sleep(10);
        }
        sender.shutDown();
      }

      try {
        send.get(10, TimeUnit.SECONDS);
      } catch (ExecutionException e) {
        Assert.fail("send failed", e.getCause());
      }
    }
  }

  @Test(dataProvider = "protocols")
  public void shutDownDuringASendDoesNotThrowNpe(String protocol) throws Exception {
    try (ServerSocket server = new ServerSocket(0)) {
      BaseMessageSender sender = connect(protocol, server.getLocalPort());
      AtomicBoolean shutDown = new AtomicBoolean();
      Runnable hook = () -> {
        shutDown.set(true);
        sender.shutDown();
      };
      // Each sender calls one of these after it takes the stream and before it writes.
      GenericMessage message = new GenericMessage() {
        @Override
        public String toString() {
          hook.run();
          return "";
        }

        @Override
        public String getMessageAsString() {
          hook.run();
          return "";
        }
      };

      try {
        sender.sendMessage(message);
      } catch (IOException expected) {
        // the socket is closed
      }

      Assert.assertTrue(shutDown.get(), "the sender was not shut down during the send");
    }
  }

  @Test
  public void stringSenderReportsAFailedWrite() throws Exception {
    try (ServerSocket server = new ServerSocket(0)) {
      BaseMessageSender sender = connect("string", server.getLocalPort());
      sender.m_clientSocket.close();

      ByteArrayOutputStream log = new ByteArrayOutputStream();
      PrintStream err = System.err;
      System.setErr(new PrintStream(log));
      try {
        sender.sendMessage(new GenericMessage());
      } finally {
        System.setErr(err);
        sender.shutDown();
      }

      Assert.assertTrue(log.toString().contains("dropping GenericMessage"), log.toString());
    }
  }

  private static BaseMessageSender connect(String protocol, int port) throws IOException {
    BaseMessageSender sender;
    switch (protocol) {
      case "object":
        sender = new SerializedMessageSender("localhost", port);
        break;
      case "json":
        sender = new JsonMessageSender("localhost", port);
        break;
      default:
        sender = new StringMessageSender("localhost", port);
    }
    sender.connect();
    return sender;
  }
}
