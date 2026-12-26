@Grab(group = 'org.osgi', module = 'osgi.core', version = '6.0.0')

import groovy.json.JsonSlurper
import org.osgi.framework.Version

import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

//
// global var
//

// need to download the classifier jar for versions <= 5.11
classifierVer = new Version("5.11")

groovyVer = System.getProperty("GROOVY_VERSION") ?: "2.4.21"
ivyVer = System.getProperty("IVY_VERSION") ?: "2.3.0"
testngRemoteVer = System.getProperty("PROJECT_VERSION") ?: "1.5.1"
jcmdVer = "1.48"
slf4jVer = "1.7.32"
jqueryVer = "3.5.1"
bshVer = "2.0b4"
guiceVer = "2.0"

workingDir = new File(System.getProperty("user.dir"))
if (System.getProperty("PROJECT_BASEDIR")) {
    workingDir = new File(System.getProperty("PROJECT_BASEDIR"))
}

println "\t:::"
println "\t::: workingDir: ${workingDir}"
println "\t::: testng remote version: ${testngRemoteVer}"
println "\t::: groovy version: ${groovyVer}"
println "\t::: ivy version: ${ivyVer}"
println "\t:::"

scriptDir = new File(workingDir.absolutePath + "/src/test/groovy")

mvnRepoDir = System.getenv("HOME") + "/.m2/repository"

groovyJar = "${mvnRepoDir}/org/codehaus/groovy/groovy-all/${groovyVer}/groovy-all-${groovyVer}.jar"
// ivy is required for groovy @Grab annotation
ivyJar = "${mvnRepoDir}/org/apache/ivy/ivy/${ivyVer}/ivy-${ivyVer}.jar"

grapeRepoDir = System.getenv("HOME") + "/.groovy/grapes"

remoteTestngJar = "${grapeRepoDir}/org.testng.testng-remote/testng-remote-dist/jars/testng-remote-dist-${testngRemoteVer}-shaded.jar"
jcmdJar = "${grapeRepoDir}/com.beust/jcommander/jars/jcommander-${jcmdVer}.jar"
slf4jJar = "${grapeRepoDir}/org.slf4j/slf4j-api/jars/slf4j-api-${slf4jVer}.jar"
jqueryJar = "${grapeRepoDir}/org.webjars/jquery/jars/jquery-${jqueryVer}.jar"
bshJar = "${grapeRepoDir}/org.beanshell/bsh/jars/bsh-${bshVer}.jar"
guiceJar = "${grapeRepoDir}/com.google.inject/guice/jars/guice-${guiceVer}.jar"

// a TestNG version that hangs must not block the other ones
downloadTimeoutSeconds = 300
testTimeoutSeconds = 120

// The events that each version must send exactly once for SimpleTest.
// Some versions also announce the start of testSkip, so it is not checked.
expectedEvents = [
        "suite start Remote", "suite finish Remote",
        "test start RemoteTest", "test finish RemoteTest",
        "start testPass", "success testPass",
        "start testFail", "failure testFail",
        "skip testSkip",
]

// [a, b] when a must come before b. The order of the test methods depends on the version.
expectedOrder = [
        ["suite start Remote", "test start RemoteTest"],
        ["test finish RemoteTest", "suite finish Remote"],
        ["start testPass", "success testPass"],
        ["start testFail", "failure testFail"],
        ["failure testFail", "skip testSkip"],
        ["start testSkip", "skip testSkip"],
]
["start testPass", "start testFail", "start testSkip", "skip testSkip"].each {
    expectedOrder << ["test start RemoteTest", it]
}
["success testPass", "failure testFail", "skip testSkip"].each {
    expectedOrder << [it, "test finish RemoteTest"]
}

resultSet = new HashMap<Integer, Set>()

//~~


def startTime = System.currentTimeMillis()
def metadata = new XmlSlurper().parse("https://repo1.maven.org/maven2/org/testng/testng/maven-metadata.xml")

// 5.14.3 and 5.14.5 lack classes that they need to run any test
def versionBlackList = ['5.14.3', '5.14.5', '6.12', '6.13', '6.14.0-RC2', '6.14.0-RC3', '7.0.0-beta2', '7.0.0-beta4', '7.1.0', '7.1.1']
if (System.getProperty('java.version').startsWith('1.7')) {
    versionBlackList.add('7.*')
}

// for example -Dtestng.versions=6.0,7.13.0
def onlyVersions = System.getProperty("testng.versions")?.split(",")*.trim()
def allVersions = metadata.versioning.versions.version*.text()
def unknownVersions = (onlyVersions ?: []) - allVersions
assert unknownVersions.isEmpty()

allVersions.findAll { onlyVersions == null || it in onlyVersions }.each { version ->
    println ">>>>>"
    println ">>>>> Testing ${version}"
    println ">>>>>"

    // skip invalid testng jar
    for (def bver : versionBlackList) {
        if (version.toString().matches(bver)) {
            println "skip testing ${version} \n"
            return
        }
    }

    def exitValue = runTestNGTest(version)
    def rset = resultSet[exitValue]
    if (rset == null) {
        rset = new ArrayList()
        resultSet[exitValue] = rset
    }
    rset << version

    println "<<<<<"
    println ">>>>> Tested ${version}: result=${exitValue}"
    println "<<<<<\n"
}

println "\nCompleted in " + (System.currentTimeMillis() - startTime) + " (ms)"


println "\nSummary report:"
resultSet.each {
    switch (it.key) {
        case 0:
            println it.key + " - PASSED:"
            break;
        case 1:
            println it.key + " - unsupported version detected:"
            break;
        case 2:
            println it.key + " - NoClassDefFoundError:"
            break;
        case 3:
            println it.key + " - WRONG EVENTS:"
            break;
        default:
            println it.key + " - OTHERS:"
    }

    println "\t" + it.value
}
println ""

// failed if all the selected versions were skipped
assert !resultSet.isEmpty()
// failed if there's any OTHER failures
assert resultSet[-1] == null
// failed if a version ran without sending the expected events
assert resultSet[3] == null

def minVer = new Version("5.14.1")
resultSet[1].each {
    // no version >= 5.14.1 will get error 'unsupported version detected'
    assert (toVersion(it.toString()).compareTo(minVer) < 0)
}
resultSet[2].each {
    // no version >= 5.14.1 will get error 'NoClassDefFoundError'
    assert (toVersion(it.toString()).compareTo(minVer) < 0)
}

/**
 * run the testng test with groovy in a separate process
 *
 * @param ver the testng version
 * @return 0 - success; 1 - unsupported version detected; 2 - NoClassDefFoundError; 3 - wrong events; -1 - others;
 */
def runTestNGTest(ver) {
    if (downloadTestNG(ver) != 0) {
        println "failed to download jars for ${ver}, skip testing"
        return -1
    }

    // a free port, so that a run never gets the events of another one
    def server = new ServerSocket(0)
    def port = server.localPort
    // returns the events once the process closes the connection
    def receiver = new FutureTask<List>({
        def events = []
        server.accept().withCloseable { socket ->
            socket.inputStream.eachLine("UTF-8") { line -> events << describe(parseMessage(line)) }
        }
        return events
    })
    Thread.startDaemon { receiver.run() }

    try {
        def testngJar = "${grapeRepoDir}/org.testng/testng/jars/testng-${ver}.jar"
        if (toVersion(ver.toString()).compareTo(classifierVer) <= 0) {
            testngJar = "${grapeRepoDir}/org.testng/testng/jars/testng-${ver}-jdk15.jar"
        }

        def classpath = "${groovyJar}:${ivyJar}:${remoteTestngJar}:${testngJar}:${jcmdJar}:${slf4jJar}"
        if (needsJquery(ver)) {
            classpath += ":${jqueryJar}"
        }
        if (needsBsh(ver)) {
            classpath += ":${bshJar}"
        }
        if (needsGuice(ver)) {
            classpath += ":${guiceJar}"
        }
        println "classpath: ${classpath}\n"

        def scriptFile = new File(scriptDir, "TestNGTest.groovy")
        // run the groovy script via Java executable rather than groovy executable, because:
        //      1) groovy has RootLoader loads groovy distributed testng jar, which is in prior to our own jar;
        //      2) groovy @Grad can't specify the order of the jar on the classpath,
        //          while testng-remote need to be on front of testng
        //          (since some older version of testng jar contains older version of RemoteTestNG)
        def result = runProcess(testTimeoutSeconds,
                "java",
                "-classpath", classpath.toString(),
                "-Dtestng.eclipse.verbose",
                "-Dtestng.eclipse.debug",
                "groovy.ui.GroovyMain",
                scriptFile.absolutePath,
                "json", "" + port)
        if (result.exitValue == 0) {
            // the exit value is also 0 when no test ran
            return hasExpectedEvents(receiver) ? 0 : 3
        } else {
            def output = result.output
            // the second message is for a jar without version, such as the ones before 5.5
            if (output.contains("is not a supported TestNG version")
                    || output.contains("Can't recognize the TestNG version on classpath")) {
                return 1
            } else if (output.contains("java.lang.NoClassDefFoundError")) {
                return 2;
            } else {
                return -1
            }
        }
    } finally {
        server.close()
    }
}

/**
 * run a process and print its output
 *
 * @return its exitValue and its output; the exit value is -1 if the process was killed after the timeout
 */
def runProcess(long timeoutSeconds, String... command) {
    def output = new StringBuffer()
    def process = new ProcessBuilder(command).directory(workingDir).redirectErrorStream(true).start()
    def outputReader = Thread.startDaemon {
        process.inputStream.eachLine { println it; output << it.toString() }
    }
    if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
        process.destroyForcibly().waitFor()
        println "killed after ${timeoutSeconds} seconds"
        return [exitValue: -1, output: output.toString()]
    }
    outputReader.join()
    return [exitValue: process.exitValue(), output: output.toString()]
}

def hasExpectedEvents(FutureTask<List> receiver) {
    def events
    try {
        events = receiver.get(5, TimeUnit.SECONDS)
    } catch (ExecutionException e) {
        println "WRONG EVENTS: the client failed: ${e.cause}"
        return false
    } catch (TimeoutException e) {
        println "WRONG EVENTS: the process ended, but the client got no connection or no end of the events"
        return false
    }
    println "received events: ${events}"

    def missing = expectedEvents - events
    // for example a second result for testSkip, or any event sent twice
    def unexpected = events.countBy { it }.findAll { event, count ->
        count > 1 || !(event in expectedEvents || event in ["suite count", "start testSkip"])
    }
    def misplaced = expectedOrder.findAll { first, second ->
        first in events && second in events && events.indexOf(first) > events.indexOf(second)
    }
    if (missing || unexpected || misplaced) {
        println "WRONG EVENTS: missing ${missing}, unexpected ${unexpected}, wrong order ${misplaced}"
    }
    return !missing && !unexpected && !misplaced
}

def parseMessage(String line) {
    // JsonSlurper ignores what follows a value, but not inside an array
    def messages = new JsonSlurper().parseText("[" + line + "]")
    assert messages.size() == 1
    return messages[0]
}

// the numbers come from MessageHelper in testng-remote
def String describe(message) {
    def data = message.data
    switch (message.type) {
        case 1: return "suite count"
        case 10: return "suite ${data.startSuiteRun ? 'start' : 'finish'} ${data.suiteName}"
        case 100: return "test ${data.testStart ? 'start' : 'finish'} ${data.testName}"
        case 1000:
            def status = [1001: "success", 1002: "failure", 1003: "skip", 1016: "start"][data.messageType]
            return "${status ?: data.messageType} ${data.testMethodName}"
        default: return "unknown message ${message}"
    }
}

/**
 * start a new process to download the dep jars,
 * since @Grad can't specify the order of the jars on the classpath
 * while we do want to make testng-remote on front of testng jar
 * that's why we not put @Grab in the TestNGTest.groovy
 *
 * @param ver the testng version
 * @return 0 - success, otherwise - failure
 */
def downloadTestNG(ver) {
    def grabScriptFile = new File(scriptDir, "grabJar_${ver}.groovy")

    grabScriptFile.withWriter { w ->
        w << "@GrabResolver(name = 'jcenter', root = 'http://jcenter.bintray.com/')" + "\n"

        if (toVersion(ver.toString()).compareTo(classifierVer) > 0) {
            w << "@Grab(group = 'org.testng', module = 'testng', version = '${ver}')" + "\n"
        } else {
            w << "@Grab(group = 'org.testng', module = 'testng', version = '${ver}', classifier = 'jdk15')" + "\n"
        }

        w << "@GrabExclude('com.google.guava:guava')" + "\n"

        w << "@Grab(group = 'com.beust', module = 'jcommander', version = '${jcmdVer}')" + "\n"
        w << "@Grab(group = 'org.slf4j', module = 'slf4j-api', version = '${slf4jVer}')" + "\n"
        w << "@Grab(group = 'org.testng.testng-remote', module = 'testng-remote-dist', version = '${testngRemoteVer}', classifier = 'shaded')" + "\n"

        if (needsJquery(ver)) {
            w << "@Grab(group = 'org.webjars', module = 'jquery', version = '${jqueryVer}')" + "\n"
        }

        if (needsBsh(ver)) {
            w << "@Grab(group = 'org.beanshell', module = 'bsh', version = '${bshVer}')" + "\n"
        }

        if (needsGuice(ver)) {
            w << "@Grab(group = 'com.google.inject', module = 'guice', version = '${guiceVer}')" + "\n"
        }

        w << "import org.testng.annotations.Test;" + "\n"
    }

    try {
        return runProcess(downloadTimeoutSeconds,
                "java",
                "-classpath", "${groovyJar}:${ivyJar}",
                "groovy.ui.GroovyMain",
                grabScriptFile.absolutePath).exitValue
    } finally {
        grabScriptFile.delete()
    }
}

// TestNG 7.4.0 to 7.5.1 fail to write reports without the jquery webjar.
// 7.5 runs without it, to check that a failed report still exits with 0.
def needsJquery(ver) {
    return ver.toString() in ["7.4.0", "7.5.1"]
}

// TestNG 5.14.1 to 6.3 need BeanShell to run any test
def needsBsh(ver) {
    def v = toVersion(ver.toString())
    return v.compareTo(new Version("5.14.1")) >= 0 && v.compareTo(new Version("6.3.1")) < 0
}

// TestNG 5.14.1 and 5.14.2 do not start without Guice.
// TestNG 6.8.15 uses an internal class of Guice 2. Without it, it finds no test and reports no error.
def needsGuice(ver) {
    return ver.toString() in ["5.14.1", "5.14.2", "6.8.15"]
}

def Version toVersion(String ver) {
    if ("5.5.m".equals(ver)) {
        ver = "5.5"
    }
    def idx = ver.indexOf("-")
    if (idx > 0) {
        ver = ver.substring(0, idx)
    }
    return new Version(ver)
}
