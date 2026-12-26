// Tests of EventReceiver, without TestNG: each case sends its lines to a new receiver, as one TestNG version does.

def suite(start) { """{"type":10,"data":{"suiteName":"Remote","startSuiteRun":${start}}}""".toString() }
def test(start) { """{"type":100,"data":{"testName":"RemoteTest","testStart":${start}}}""".toString() }
def result(type, method) { """{"type":1000,"data":{"messageType":${type},"testMethodName":"${method}"}}""".toString() }

def isAccepted(List<String> lines, String version = "7.0.0") {
    return new EventReceiver().withCloseable { receiver ->
        new Socket(InetAddress.loopbackAddress, receiver.port).withCloseable { socket ->
            socket.outputStream.withWriter("UTF-8") { it << lines.join("\n") + "\n" }
        }
        receiver.hasExpectedEvents(version)
    }
}

def valid = [
        '{"type":1,"data":{"suiteCount":1,"testCount":1}}',
        suite(true), test(true),
        result(1016, "testPass"), result(1001, "testPass"),
        result(1016, "testFail"), result(1002, "testFail"),
        result(1003, "testSkip"),
        test(false), suite(false),
]
def last = valid.last()

// what replaces the last message, which is otherwise valid
def malformed = [
        "trailing garbage"                    : last + " garbage",
        "end of an array and trailing garbage": last + "] garbage",
        "comment"                             : last + " // comment",
        "two objects"                         : last + last,
        "two objects with a comma"            : last + "," + last,
        "array"                               : "[" + last + "]",
        "array of pairs"                      : '[["type",10],["data",{"suiteName":"Remote","startSuiteRun":false}]]',
        "truncated object"                    : last[0..-2],
        "trailing comma"                      : last[0..-2] + ",}",
        "no JSON"                             : "garbage",
        "empty line"                          : "",
        "null message"                        : "null",
        "null data"                           : '{"type":10,"data":null}',
        "no data"                             : '{"type":10}',
        "no suite flag"                       : '{"type":10,"data":{"suiteName":"Remote"}}',
        "null suite flag"                     : '{"type":10,"data":{"suiteName":"Remote","startSuiteRun":null}}',
        "number as suite flag"                : '{"type":10,"data":{"suiteName":"Remote","startSuiteRun":0}}',
        "text as suite flag"                  : '{"type":10,"data":{"suiteName":"Remote","startSuiteRun":""}}',
        "data is not an object"               : '{"type":10,"data":"Remote"}',
        "no type"                             : '{"data":{"suiteName":"Remote","startSuiteRun":false}}',
]

assert isAccepted(valid)

// TestNG 2.x does not tell when a method starts
def withoutStarts = valid.findAll { !it.contains("1016") }
assert isAccepted(withoutStarts, "2.0")
assert !isAccepted(withoutStarts)
assert !isAccepted(valid, "2.0")
// two results before the start of their test
assert !isAccepted(withoutStarts[0, 1, 3, 4, 2, 5, 6, 7], "2.0")

malformed.each { name, line ->
    println "malformed message: ${name}"
    assert !isAccepted(valid[0..-2] + line): name
    // a failed run has no effect on the next one
    assert isAccepted(valid): "valid run after: ${name}"
}

// the same check for the start and the end of a test
["", ',"testStart":null', ',"testStart":"false"'].each { flag ->
    def line = """{"type":100,"data":{"testName":"RemoteTest"${flag}}}""".toString()
    assert !isAccepted(valid.collect { it == test(false) ? line : it }): line
    assert !isAccepted(valid.collect { it == test(true) ? line : it }): line
}

assert !isAccepted([])
assert !isAccepted(valid.drop(1))
assert !isAccepted(['{"type":1,"data":{"suiteCount":1,"testCount":0}}'] + valid.drop(1))
assert !isAccepted(['{"type":1,"data":{"suiteCount":1}}'] + valid.drop(1))
assert !isAccepted(valid - result(1003, "testSkip"))
assert !isAccepted(valid + last)
assert !isAccepted(valid.reverse())

println "EventReceiverTest passed"
