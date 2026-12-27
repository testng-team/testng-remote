package remoteconsumer;

import org.testng.ITestContext;
import org.testng.ITestListener;
import org.testng.ITestResult;
import org.testng.compat.ConfigurationEvents;
import org.testng.remote.strprotocol.MessageHub;
import org.testng.remote.strprotocol.TestMessage;
import org.testng.remote.strprotocol.TestResultMessage;

/** Sends the same messages as the adapters of testng-remote. */
class SendingListener implements ITestListener, ConfigurationEvents {

  private final MessageHub m_hub;

  SendingListener(MessageHub hub) {
    m_hub = hub;
  }

  @Override
  public void onStart(ITestContext context) {
    m_hub.sendMessage(new TestMessage(context, true));
  }

  @Override
  public void onFinish(ITestContext context) {
    m_hub.sendMessage(new TestMessage(context, false));
  }

  @Override
  public void onTestStart(ITestResult result) {
    send(result);
  }

  @Override
  public void onTestSuccess(ITestResult result) {
    send(result);
  }

  @Override
  public void onTestFailure(ITestResult result) {
    send(result);
  }

  @Override
  public void onTestSkipped(ITestResult result) {
    send(result);
  }

  @Override
  public void onTestFailedButWithinSuccessPercentage(ITestResult result) {
    send(result);
  }

  @Override
  public void onConfigurationFailure(ITestResult result) {
    send(result);
  }

  @Override
  public void onConfigurationSkip(ITestResult result) {
    send(result);
  }

  private void send(ITestResult result) {
    m_hub.sendMessage(new TestResultMessage(result.getTestContext(), result));
  }
}
