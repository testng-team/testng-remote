package org.testng.remote;

import java.io.ByteArrayOutputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;

import org.testng.remote.strprotocol.IMessage;
import org.testng.remote.strprotocol.JsonMessageSender;
import org.testng.remote.strprotocol.SuiteMessage;
import org.testng.remote.strprotocol.TestMessage;
import org.testng.remote.strprotocol.TestResultMessage;

/**
 * Does what the adapter for TestNG 2.0 needs from the core. {@link RemoteTestNGVersionTest} runs it
 * without TestNG on the classpath, so it must not use any class of TestNG.
 */
public class MessagesWithoutTestNG implements Runnable {

  @Override
  public void run() {
    try {
      Class.forName("org.testng.ISuite");
      throw new AssertionError("TestNG is on the classpath");
    } catch (ClassNotFoundException e) {
      // expected
    }

    try {
      TestNGArgs.parse("-log", "high");
      throw new AssertionError("accepted a wrong value");
    } catch (IllegalStateException e) {
      // expected, because there is no TestNGException
    }

    List<IMessage> messages = List.of(
        new SuiteMessage("suite", true, 0),
        new TestMessage(true, "suite", "test", 1, 0, 0, 0, 0),
        new TestResultMessage(1001, "suite", "test", "Class", "method", "method", "Class",
            new String[0], 0, 0, null, 1, 0));
    try (ServerSocket server = new ServerSocket(0);
        ObjectOutputStream out = new ObjectOutputStream(new ByteArrayOutputStream())) {
      JsonMessageSender sender = new JsonMessageSender("localhost", server.getLocalPort());
      sender.connect();
      try (Socket client = server.accept()) {
        for (IMessage message : messages) {
          out.writeObject(message);
          sender.sendMessage(message);
        }
      } finally {
        sender.shutDown();
      }
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
