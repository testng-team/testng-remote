package remoteconsumer;

import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** A launcher that never stops to send messages. */
public class EndlessSender {

  static final String MESSAGE = "[EndlessSender] started";

  private EndlessSender() {}

  public static void main(String[] args) throws Exception {
    System.out.println(MESSAGE);
    try (Socket socket = new Socket(InetAddress.getByName("localhost"), Integer.parseInt(args[0]))) {
      OutputStream out = socket.getOutputStream();
      while (true) {
        out.write("{}\n".getBytes(StandardCharsets.UTF_8));
        Thread.sleep(10);
      }
    }
  }
}
