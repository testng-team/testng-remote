package org.testng.remote.strprotocol;

import static org.testng.remote.RemoteTestNG.isVerbose;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.StringReader;
import java.io.UnsupportedEncodingException;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.InstanceCreator;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;

public class JsonMessageSender extends BaseMessageSender {

  public JsonMessageSender(String host, int port) {
    super(host, port, false);
  }

  public JsonMessageSender(String host, int port, boolean ack) {
    super(host, port, ack);
  }

  @Override
  public void sendMessage(IMessage message) throws Exception {
    OutputStream out = outStreamFor(message);
    if (out == null) {
      return;
    }

    synchronized (out) {
      if (outStreamFor(message) == null) {
        return;
      }
      int ackCount = getAckCount();
      p("Sending message " + message);

      BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(out, "UTF-8"));
      JsonWriter writer = new JsonWriter(bw);
      writeMessage(writer, message);
      bw.newLine();
      bw.flush();

      waitForAck(ackCount);
    }
  }

  void writeMessage(JsonWriter writer, IMessage message) throws IOException {
    writer.beginObject();

    MessageType messageType = message.getType();
    writer.name("type").value(messageType.getValue());
    writer.name("data");
    // Without it, Gson looks for a constructor. This loads the types of all of them, and TestNG 2.0
    // and 2.1 have no org.testng.ITestContext. Gson never calls it, because it only writes here.
    InstanceCreator<IMessage> noInstance = type -> {
      throw new UnsupportedOperationException();
    };
    Gson gson = new GsonBuilder().registerTypeAdapter(message.getClass(), noInstance).create();
    gson.toJson(message, message.getClass(), writer);

    writer.endObject();
  }

  @Override
  public IMessage receiveMessage() throws Exception {
    if (m_inReader == null) {
      try {
        m_inReader = new BufferedReader(new InputStreamReader(m_inStream, "UTF-8"));
      } catch (UnsupportedEncodingException e) {
        m_inReader = new BufferedReader(new InputStreamReader(m_inStream));
      }
    }
    String msg = m_inReader.readLine();
    p("received message: " + msg);

    IMessage message = null;
    if (msg != null) {
      message = deserializeMessage(msg);
    }

    try {
      sendAck();
    } catch (Exception e) {
      if (isVerbose()) {
        System.out.println("sendAck failed with error: " + e.getMessage());
        e.printStackTrace();
      }
    }
    return message;
  }

  IMessage deserializeMessage(String jsonMsg) throws IOException {
    try (JsonReader reader = new JsonReader(new StringReader(jsonMsg))) {
      reader.beginObject();

      String name = reader.nextName();
      if (!"type".equals(name)) {
        throw new IOException("type node first");
      }

      int msgType = reader.nextInt();
      MessageType type = MessageType.fromValue(msgType);
      if (type == null) {
        throw new IOException("unknown message type: " + msgType + ", raw json: " + jsonMsg);
      }

      name = reader.nextName();
      if (!"data".equals(name)) {
        throw new IOException("data node then");
      }

      Gson gson = new GsonBuilder().create();
      IMessage message = null;
      switch (type) {
      case GENERIC:
        message = gson.fromJson(reader, GenericMessage.class);
        break;
      case SUITE:
        message = gson.fromJson(reader, SuiteMessage.class);
        break;
      case TEST:
        message = gson.fromJson(reader, TestMessage.class);
        break;
      case TEST_RESULT:
        message = gson.fromJson(reader, TestResultMessage.class);
        break;
      default:
        throw new IOException("unsupported message type: " + msgType + ", raw json: " + jsonMsg);
      }

      reader.endObject();

      return message;
    }
  }

  private static void p(String msg) {
    if (isVerbose()) {
      System.out.println("[JsonMessageSender] " + msg); //$NON-NLS-1$
    }
  }
}
