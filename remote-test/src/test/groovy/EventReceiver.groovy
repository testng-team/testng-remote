import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken

import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * The client of one run: it receives the messages of testng-remote, one JSON object per line, and checks them. Any
 * problem with them, such as a malformed message, is a failure of this run only.
 */
class EventReceiver implements Closeable {

    // The events that each version must send exactly once for SimpleTest. Before 4.0, TestNG does not tell when a method
    // starts.
    // Some versions also announce the start of testSkip, so it is not checked.
    static final List<String> EXPECTED_EVENTS = [
            "1 suites, 1 tests",
            "suite start Remote", "suite finish Remote",
            "test start RemoteTest", "test finish RemoteTest",
            "start testPass", "success testPass",
            "start testFail", "failure testFail",
            "skip testSkip",
    ]

    // [a, b] when a must come before b. The order of the test methods depends on the version.
    static final List<List<String>> EXPECTED_ORDER = [
            ["1 suites, 1 tests", "suite start Remote"],
            ["suite start Remote", "test start RemoteTest"],
            ["test finish RemoteTest", "suite finish Remote"],
            ["start testPass", "success testPass"],
            ["start testFail", "failure testFail"],
            ["failure testFail", "skip testSkip"],
            ["start testSkip", "skip testSkip"],
    ] + ["start testPass", "start testFail", "start testSkip", "skip testSkip"].collect {
        ["test start RemoteTest", it]
    } + ["success testPass", "failure testFail", "skip testSkip"].collect {
        [it, "test finish RemoteTest"]
    }

    // a free port, so that a run never gets the events of another one
    private final ServerSocket server = new ServerSocket(0)
    // returns the messages once the process closes the connection
    private final FutureTask<List<Map>> client = new FutureTask<List<Map>>({ receive() })

    EventReceiver() {
        Thread.startDaemon { client.run() }
    }

    int getPort() {
        return server.localPort
    }

    @Override
    void close() {
        server.close()
    }

    /** Checks the events of SimpleTest. */
    boolean hasExpectedEvents(String version) {
        def messages = getMessages()
        if (messages == null) {
            return false
        }
        def events = messages.collect { describe(it) }
        println "received events: ${events}"

        def isStartUnknown = version in ["2.0", "2.1", "2.4"]
        def expected = EXPECTED_EVENTS.findAll { !isStartUnknown || !it.startsWith("start ") }
        def missing = expected - events
        // for example a second result for testSkip, or any event sent twice
        def unexpected = events.countBy { it }.findAll { event, count ->
            count > 1 || !(event in expected || event == "start testSkip" && !isStartUnknown)
        }
        def misplaced = EXPECTED_ORDER.findAll { first, second ->
            first in events && second in events && events.indexOf(first) > events.indexOf(second)
        }
        if (missing || unexpected || misplaced) {
            println "WRONG EVENTS: missing ${missing}, unexpected ${unexpected}, wrong order ${misplaced}"
        }
        return !missing && !unexpected && !misplaced
    }

    /** Checks the content of all the messages, for the suite that {@link DetailedMessages} gives for this version. */
    boolean hasExpectedDetails(String version) {
        def messages = getMessages()
        if (messages == null) {
            return false
        }
        def problems = DetailedMessages.findProblems(version, messages)
        if (problems) {
            println "WRONG EVENTS: ${problems.join('\n    ')}"
        }
        return !problems
    }

    /** @return null if the client failed */
    private List<Map> getMessages() {
        try {
            return client.get(5, TimeUnit.SECONDS)
        } catch (ExecutionException e) {
            println "WRONG EVENTS: the client failed: ${e.cause}"
        } catch (TimeoutException e) {
            println "WRONG EVENTS: the process ended, but the client got no connection or no end of the events"
        }
        return null
    }

    private List<Map> receive() {
        def messages = []
        server.accept().withCloseable { socket ->
            socket.inputStream.eachLine("UTF-8") { line ->
                def message = parseMessage(line)
                // fails if the message is malformed
                describe(message)
                messages << message
            }
        }
        return messages
    }

    /**
     * @return the only JSON object of the line. JsonSlurper is not strict enough: it ignores what follows the object.
     */
    static Map parseMessage(String line) {
        def reader = new JsonReader(new StringReader(line))
        reader.strictness = Strictness.STRICT
        // Gson also reads a map from null and from an array of pairs
        def isObject = reader.peek() == JsonToken.BEGIN_OBJECT
        def message = new Gson().getAdapter(Map).read(reader)
        if (!isObject || reader.peek() != JsonToken.END_DOCUMENT) {
            throw new JsonParseException("Not exactly one JSON object: ${line}")
        }
        return message
    }

    // the numbers come from MessageHelper in testng-remote
    private static String describe(Map message) {
        def data = message.data
        if (!(data instanceof Map)) {
            throw new JsonParseException("No data in the message: ${message}")
        }
        switch (message.type) {
            case 1: return "${data.suiteCount as int} suites, ${data.testCount as int} tests"
            case 10: return "suite ${startOrFinish(data.startSuiteRun)} ${data.suiteName}"
            case 100: return "test ${startOrFinish(data.testStart)} ${data.testName}"
            case 1000: return "${status(data.messageType)} ${data.testMethodName}"
            default: return "unknown message ${message}"
        }
    }

    static String startOrFinish(isStart) {
        // otherwise a message without this flag would be a finish
        if (!(isStart instanceof Boolean)) {
            throw new JsonParseException("Not a boolean: ${isStart}")
        }
        return isStart ? "start" : "finish"
    }

    static String status(messageType) {
        switch (messageType) {
            case 1001: return "success"
            case 1002: return "failure"
            case 1003: return "skip"
            case 1016: return "start"
            default: return "unknown status ${messageType}"
        }
    }
}
