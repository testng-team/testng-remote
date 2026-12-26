import groovy.transform.CompileStatic

/**
 * Receives the messages of the object and string protocols with the classes of testng-remote, as the Eclipse plug-in
 * does. It gives them the same shape as JsonSource, with only what EventReceiver needs for SimpleTest.
 *
 * <p>Compiled statically, because a dynamic call reads the constructors of the message classes. They name types of
 * TestNG, which is not on the classpath here.
 */
@CompileStatic
class IdeSource implements Closeable {

    private static final String PACKAGE = "org.testng.remote.strprotocol."

    final int port = findFreePort()
    private final String protocol
    private final URLClassLoader loader
    private final Object receiver

    IdeSource(String protocol, File testngRemoteJar) {
        this.protocol = protocol
        loader = new URLClassLoader([testngRemoteJar.toURI().toURL()] as URL[], ClassLoader.platformClassLoader)
        def type = loader.loadClass(PACKAGE + (protocol == "object" ? "SerializedMessageSender" : "StringMessageSender"))
        receiver = type.getConstructor(String, int).newInstance("localhost", port)
    }

    /**
     * With the string protocol, the receiver always gives 0 suites and 0 tests, for all versions of TestNG: GenericMessage
     * puts no delimiter between the name of a count and its value.
     */
    boolean hasCounts() {
        return protocol != "string"
    }

    List<Map> receive() {
        call(receiver, "initReceiver")
        List<Map> messages = []
        // null at the end of the stream, and for a message that the receiver cannot read
        for (Object message = call(receiver, "receiveMessage"); message != null; message = call(receiver, "receiveMessage")) {
            messages << toMap(message)
        }
        return messages
    }

    @Override
    void close() {
        try {
            call(receiver, "stopReceiver")
        } finally {
            call(receiver, "shutDown")
            loader.close()
        }
    }

    private static Map toMap(Object message) {
        int type = call(call(message, "getType"), "getValue") as int
        Map data
        switch (type) {
            case 1:
                data = [suiteCount: call(message, "getSuiteCount"), testCount: call(message, "getTestCount")]
                break
            case 10:
                data = [suiteName: call(message, "getSuiteName"), startSuiteRun: call(message, "isMessageOnStart")]
                break
            case 100:
                data = [testName: call(message, "getTestName"), testStart: call(message, "isTestStart")]
                break
            default:
                data = [messageType: call(message, "getResult"), testMethodName: call(message, "getMethod")]
        }
        return [type: type, data: data]
    }

    private static Object call(Object target, String method) {
        return target.getClass().getMethod(method).invoke(target)
    }

    // the receivers of testng-remote do not tell which port they got
    private static int findFreePort() {
        def socket = new ServerSocket(0)
        try {
            return socket.localPort
        } finally {
            socket.close()
        }
    }
}
