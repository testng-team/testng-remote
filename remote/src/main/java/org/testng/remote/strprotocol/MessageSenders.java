package org.testng.remote.strprotocol;

/** Creates the sender for the options of the command line. */
public final class MessageSenders {

  private MessageSenders() {}

  /**
   * @param protocol the name of the protocol, or <code>null</code> to choose it from the ports
   * @param serPort the port for the object and json protocols
   * @param port the port for the string protocol
   */
  public static IMessageSender create(
      String protocol, String host, Integer serPort, Integer port, boolean ack) {
    if (protocol != null) {
      switch (protocol) {
      case "object":
        return new SerializedMessageSender(host, serPort, ack);
      case "string":
        return new StringMessageSender(host, port);
      case "json":
        return new JsonMessageSender(host, serPort, ack);
      case "stdout":
        return new StdoutMessageSender();
      default:
        throw new IllegalArgumentException("unrecognized protocol: " + protocol);
      }
    }

    // fall back to original behaviour
    return serPort != null
        ? new SerializedMessageSender(host, serPort, ack)
        : new StringMessageSender(host, port);
  }
}
