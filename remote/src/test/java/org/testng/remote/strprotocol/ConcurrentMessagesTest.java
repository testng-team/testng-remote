package org.testng.remote.strprotocol;

import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import test.remote.MessageServer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Tests that run in parallel share one {@link MessageHub}. */
public class ConcurrentMessagesTest {
  private static final int THREADS = 8;
  private static final int MESSAGES_PER_THREAD = 200;

  // Longer than the buffers of the senders, so each message needs several writes.
  private static final String SUITE_NAME = String.join("", Collections.nCopies(20_000, "s"));

  @DataProvider
  public Object[][] protocols() {
    return new Object[][] {
      {MessageServer.Protocol.JSON},
      {MessageServer.Protocol.SERIALIZED},
      {MessageServer.Protocol.STRING},
    };
  }

  @Test(dataProvider = "protocols", timeOut = 60_000)
  public void messagesOfSeveralThreadsArriveComplete(MessageServer.Protocol protocol)
      throws Exception {
    ExecutorService executor = Executors.newFixedThreadPool(THREADS + 1);
    try (MessageServer server = new MessageServer()) {
      Future<List<IMessage>> received = executor.submit(() -> server.receiveAll(protocol));
      MessageHub hub = new MessageHub(createSender(protocol, server.getPort()));
      hub.connect();
      try {
        // As in a real run, one thread sends the first message before the others start.
        hub.sendMessage(message("first", 0));
        sendFromAllThreads(hub, executor);
      } finally {
        hub.shutDown();
      }

      List<IMessage> messages = received.get(30, TimeUnit.SECONDS);

      Set<String> names = new TreeSet<>();
      for (IMessage message : messages) {
        TestMessage test = (TestMessage) message;
        Assert.assertEquals(test.getSuiteName(), SUITE_NAME);
        names.add(test.getTestName() + " " + test.getTestMethodCount());
      }
      Assert.assertEquals(messages.size(), THREADS * MESSAGES_PER_THREAD + 1);
      Assert.assertEquals(names, expectedNames());
    } finally {
      executor.shutdownNow();
    }
  }

  private static void sendFromAllThreads(MessageHub hub, ExecutorService executor)
      throws Exception {
    CountDownLatch start = new CountDownLatch(1);
    List<Future<?>> senders = new ArrayList<>();
    for (int t = 0; t < THREADS; t++) {
      String name = "thread" + t;
      senders.add(executor.submit(() -> {
        start.await();
        for (int i = 0; i < MESSAGES_PER_THREAD; i++) {
          hub.sendMessage(message(name, i));
        }
        return null;
      }));
    }
    start.countDown();
    for (Future<?> sender : senders) {
      sender.get(30, TimeUnit.SECONDS);
    }
  }

  private static Set<String> expectedNames() {
    Set<String> result = new TreeSet<>();
    result.add("first 0");
    for (int t = 0; t < THREADS; t++) {
      for (int i = 0; i < MESSAGES_PER_THREAD; i++) {
        result.add("thread" + t + " " + i);
      }
    }
    return result;
  }

  private static TestMessage message(String testName, int number) {
    return new TestMessage(true, SUITE_NAME, testName, number, 0, 0, 0, 0);
  }

  private static IMessageSender createSender(MessageServer.Protocol protocol, int port) {
    switch (protocol) {
      case JSON:
        return new JsonMessageSender("localhost", port);
      case SERIALIZED:
        return new SerializedMessageSender("localhost", port);
      default:
        return new StringMessageSender("localhost", port);
    }
  }
}
