package test.remote;

import org.testng.remote.strprotocol.IMessage;
import org.testng.remote.strprotocol.IMessageSender;
import org.testng.remote.strprotocol.JsonMessageSender;
import org.testng.remote.strprotocol.SerializedMessageSender;
import org.testng.remote.strprotocol.StringMessageSender;

import java.io.IOException;
import java.io.InputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

/**
 * Receives the messages of one client, as an IDE does.
 *
 * <p>The system chooses the port and this class keeps it open, so no other process can take it. Every
 * wait has a limit.
 */
public class MessageServer implements AutoCloseable {
  private static final int TIMEOUT_MILLIS = 20_000;

  /** How the client writes its messages. */
  public enum Protocol { JSON, SERIALIZED, STRING }

  private final ServerSocket m_server;

  public MessageServer() throws IOException {
    m_server = new ServerSocket(0);
    m_server.setSoTimeout(TIMEOUT_MILLIS);
  }

  public int getPort() {
    return m_server.getLocalPort();
  }

  /** Waits for the client, then reads its messages until it closes the connection. */
  public List<IMessage> receiveAll(Protocol protocol) throws Exception {
    List<IMessage> result = new ArrayList<>();
    try (Socket socket = m_server.accept()) {
      socket.setSoTimeout(TIMEOUT_MILLIS);
      IMessageSender receiver = createReceiver(protocol, socket.getInputStream());
      IMessage message = receiver.receiveMessage();
      while (message != null) {
        result.add(message);
        message = receiver.receiveMessage();
      }
    }
    return result;
  }

  private static IMessageSender createReceiver(Protocol protocol, InputStream in) {
    switch (protocol) {
      case JSON:
        return new JsonMessageSender(null, 0) {
          {
            m_inStream = in;
          }
        };
      case SERIALIZED:
        return new SerializedMessageSender(null, 0) {
          {
            m_inStream = in;
          }
        };
      default:
        return new StringMessageSender(null, 0) {
          {
            m_inStream = in;
          }
        };
    }
  }

  @Override
  public void close() throws IOException {
    m_server.close();
  }
}
