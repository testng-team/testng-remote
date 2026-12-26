package org.testng.remote;

public interface IRemoteTestNG {

    void dontExit(boolean dontExit);
    void setDebug(boolean debug);
    void setAck(boolean ack);
    void configure(TestNGArgs args);
    void setHost(String host);
    void setSerPort(Integer serPort);
    void setProtocol(String protocol);
    void setPort(Integer port);
    void run();
}
