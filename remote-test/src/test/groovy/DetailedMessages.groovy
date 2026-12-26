/**
 * The content of the messages for detailed.xml: counters, parameters, repeated invocations, configuration methods and
 * excluded methods. A few versions are enough, one for each API that remote2_0 and remote4_4 meet. TestNG 2.0 and 2.1
 * have less to check, so they run detailed-2.0.xml.
 */
class DetailedMessages {

    static final List<String> VERSIONS = ["2.0", "2.1", "4.0", "4.4.7", "5.1", "5.5", "5.12.1", "5.14"]

    static String suiteFile(String version) {
        if (version in ["2.0", "2.1"]) {
            return "detailed-2.0.xml"
        }
        // no @BeforeClass before 5.0
        return version in ["4.0", "4.4.7"] ? "detailed-4.4.xml" : "detailed.xml"
    }

    static List<String> findProblems(String version, List<Map> messages) {
        def expected = version in ["2.0", "2.1"] ? expectedMessages2(version) : expectedMessages(version)
        def received = messages.collect { describe(it) }
        def problems = []
        expected.countBy { it }.each { message, count ->
            if (received.count(message) != count) {
                problems << "expected ${count} times, received ${received.count(message)} times: ${message}"
            }
        }
        (received - expected).each { problems << "unexpected: ${it}" }
        // the order of the methods depends on the version
        if (received.take(2) != expected.take(2) || received.last() != expected.last()) {
            problems << "wrong first or last messages: ${received}"
        }
        return problems
    }

    private static List<String> expectedMessages2(String version) {
        def result = [
                "1 suites, 2 tests",
                "suite start: 0 methods, excluded []",
                "test start Methods: 2 methods, 0 passed, 0 failed, 0 skipped",
                "success MethodsSample2_0.passing(), 0 of 1",
                "failure MethodsSample2_0.failing()",
                "test finish Methods: 2 methods, 1 passed, 1 failed, 0 skipped",
                "test start Configuration: 1 methods, 0 passed, 0 failed, 0 skipped",
                "success ConfigurationSample2_0.runsAnyway(), 0 of 1",
                "test finish Configuration: 1 methods, 1 passed, 0 failed, 0 skipped",
        ]
        if (version == "2.0") {
            // 2.1 does not tell its listeners about it
            result << "failure ConfigurationSample2_0.failingConfiguration()"
        }
        // 3 tests and 2 configuration methods
        return result + "suite finish: 5 methods, excluded []"
    }

    private static List<String> expectedMessages(String version) {
        def is4 = version in ["4.0", "4.4.7"]
        // ITestNGMethod#getCurrentInvocationCount() exists since 5.5
        def hasInvocationNumber = !(version in ["4.0", "4.4.7", "5.1"])
        // before 5.13, a suite knows its excluded methods only once it has run, and before 4.6, never
        def excluded = is4 ? [] : ["ConfigurationSample.excludedWithDescription (why it is excluded)",
                                     "MethodsSample.excluded"]
        def excludedAtStart = version == "5.14" ? excluded : []
        // the parameters of a result exist since 4.7
        def parameters = is4 ? ["", ""] : ["a, 1", "b, 2"]

        def result = [
                "1 suites, 2 tests",
                "suite start: 0 methods, excluded ${excludedAtStart}",
                "test start Methods: 2 methods, 0 passed, 0 failed, 0 skipped",
                "test finish Methods: 2 methods, 5 passed, 0 failed, 0 skipped",
        ]
        parameters.eachWithIndex { values, index ->
            result << "start MethodsSample.withParameters(${values})"
            result << "success MethodsSample.withParameters(${values}), ${hasInvocationNumber ? index + 1 : 0} of 1"
        }
        (1..3).each {
            result << "start MethodsSample.repeated()"
            result << "success MethodsSample.repeated(), ${hasInvocationNumber ? it : 0} of 3"
        }
        def configuration = is4 ? "ConfigurationSample4_4" : "ConfigurationSample"
        result.addAll([
                "test start Configuration: 1 methods, 0 passed, 0 failed, 0 skipped",
                "failure ${configuration}.failingConfiguration()",
                "skip ${configuration}.skippedConfiguration()",
                "start ${configuration}.skippedTest()",
                "skip ${configuration}.skippedTest()",
                "test finish Configuration: 1 methods, 0 passed, 0 failed, 1 skipped",
        ])
        // 5 test invocations and 2 configuration methods, but 4.x counts each method once
        result << "suite finish: ${is4 ? 4 : 7} methods, excluded ${excluded}"
        return result*.toString()
    }

    private static String describe(Map message) {
        def data = message.data
        switch (message.type) {
            case 1:
                return "${data.suiteCount as int} suites, ${data.testCount as int} tests"
            case 10:
                def excluded = data.excludedMethods.sort().collect {
                    def description = data.m_descriptions?.get(it)
                    description ? "${it} (${description})" : it
                }
                return "suite ${EventReceiver.startOrFinish(data.startSuiteRun)}: ${data.methodCount as int} methods, " +
                        "excluded ${excluded}"
            case 100:
                return "test ${EventReceiver.startOrFinish(data.testStart)} ${data.testName}: " +
                        "${data.testMethodCount as int} methods, ${data.passedTestCount as int} passed, " +
                        "${data.failedTestCount as int} failed, ${data.skippedTestCount as int} skipped"
            default:
                def status = EventReceiver.status(data.messageType)
                def invocation = "${status} ${data.testClassName}.${data.testMethodName}(${data.parameters.join(', ')})"
                return status == "success"
                        ? "${invocation}, ${data.currentInvocationCount as int} of ${data.invocationCount as int}"
                        : invocation
        }
    }
}
