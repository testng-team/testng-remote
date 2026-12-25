package org.testng.remote.strprotocol;

import java.io.IOException;
import java.net.ServerSocket;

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
      IMessageSender sender = connect(protocol, server.getLocalPort());
      sender.shutDown();

      sender.sendMessage(new GenericMessage());
    }
  }

  @Test
  public void jsonShutDownDuringSendDoesNotThrowNpe() throws Exception {
    try (ServerSocket server = new ServerSocket(0)) {
      final IMessageSender sender = connect("json", server.getLocalPort());
      // toString() runs after the sender checks the stream and before it writes.
      GenericMessage message = new GenericMessage() {
        @Override
        public String toString() {
          sender.shutDown();
          return "";
        }
      };

      try {
        sender.sendMessage(message);
      } catch (IOException expected) {
        // the socket is closed
      }
    }
  }

  private static IMessageSender connect(String protocol, int port) throws IOException {
    IMessageSender sender;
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
