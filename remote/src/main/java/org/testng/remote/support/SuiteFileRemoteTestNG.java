package org.testng.remote.support;

import java.util.List;

import org.testng.remote.IRemoteTestNG;
import org.testng.remote.TestNGArgs;
import org.testng.remote.TestNGErrors;
import org.testng.remote.strprotocol.GenericMessage;
import org.testng.remote.strprotocol.MessageHub;
import org.testng.remote.strprotocol.MessageSenders;

/**
 * The common part of the adapters for the very old versions of TestNG, which only run suite files.
 *
 * <p>This class must not name any type of TestNG, because the oldest versions have them in another
 * package.
 *
 * @param <S> the type of a suite
 */
public abstract class SuiteFileRemoteTestNG<S> implements IRemoteTestNG {

  private final String[] m_options;
  private String m_host;
  private Integer m_port;
  private Integer m_serPort;
  private String m_protocol;
  private boolean m_debug;
  private boolean m_dontExit;
  private boolean m_ack;
  private TestNGArgs m_args;

  /** @param options the only options of TestNG that this adapter accepts */
  protected SuiteFileRemoteTestNG(String... options) {
    m_options = options;
  }

  protected abstract List<S> parseSuites(List<String> files) throws Exception;

  protected abstract int countTests(S suite) throws Exception;

  /** Runs the suites, and sends all the messages but the first one, which gives the counts. */
  protected abstract void runSuites(List<S> suites, TestNGArgs args, MessageHub hub)
      throws Exception;

  @Override
  public void dontExit(boolean dontExit) {
    m_dontExit = dontExit;
  }

  @Override
  public void setDebug(boolean debug) {
    m_debug = debug;
  }

  @Override
  public void setAck(boolean ack) {
    m_ack = ack;
  }

  @Override
  public void setHost(String host) {
    m_host = host == null || host.isEmpty() ? "localhost" : host;
  }

  @Override
  public void setSerPort(Integer serPort) {
    m_serPort = serPort;
  }

  @Override
  public void setProtocol(String protocol) {
    m_protocol = protocol;
  }

  @Override
  public void setPort(Integer port) {
    m_port = port;
  }

  @Override
  public void configure(TestNGArgs args) {
    args.allowOnly(m_options);
    if (args.suiteFiles.isEmpty()) {
      throw TestNGErrors.create("With this version of TestNG, you need to specify a suite file");
    }
    m_args = args;
  }

  @Override
  public void run() {
    MessageHub hub =
        new MessageHub(MessageSenders.create(m_protocol, m_host, m_serPort, m_port, m_ack));
    hub.setDebug(m_debug);
    int exitCode = 0;
    try {
      hub.connect();

      // Read the files after the connection: in debug mode, the client creates them late.
      List<S> suites = parseSuites(m_args.suiteFiles);
      int testCount = 0;
      for (S suite : suites) {
        testCount += countTests(suite);
      }
      GenericMessage message = new GenericMessage();
      message.setSuiteCount(suites.size());
      message.setTestCount(testCount);
      hub.sendMessage(message);

      runSuites(suites, m_args, hub);
    } catch (Throwable cause) {
      exitCode = 1;
      cause.printStackTrace(System.err);
    } finally {
      hub.shutDown();
      if (!m_debug && !m_dontExit) {
        System.exit(exitCode);
      }
    }
  }
}
