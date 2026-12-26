package org.testng.remote.strprotocol;

import org.testng.Assert;
import org.testng.annotations.Test;

public class GenericMessageTest {

  @Test
  public void theStringProtocolKeepsTheCounts() {
    GenericMessage message = new GenericMessage(MessageType.GENERIC);
    message.setSuiteCount(2);
    message.setTestCount(13);

    GenericMessage received =
        MessageHelper.unmarshallGenericMessage(message.getMessageAsString());

    Assert.assertEquals(received.getType(), MessageType.GENERIC);
    Assert.assertEquals(received.getSuiteCount(), 2);
    Assert.assertEquals(received.getTestCount(), 13);
  }
}
