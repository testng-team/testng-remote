import org.testng.remote.RemoteTestNG;
//import org.testng.annotations.BeforeClass;
//import org.testng.annotations.AfterClass;
import org.testng.annotations.Test;

class SimpleTest {

//    @BeforeClass
//    def setUp() {
//        println "BeforeClass: setUp"
//    }
//
//    @AfterClass
//    def tearDown() {
//        println "AfterClass: tearDown"
//    }

    @Test
    void testPass() {
        println "testPass"
    }

    @Test
    void testFail() {
        throw new AssertionError("Expected failure")
    }

    @Test(dependsOnMethods = "testFail")
    void testSkip() {
        println "testSkip"
    }
}

def DEBUG = false

if (DEBUG) {
    println "===== Classpath BEGIN ====="
//    println "root loader:"
//    this.class.classLoader.rootLoader.URLs.each { println it }

    println "\nsystem loader:"
    ClassLoader.systemClassLoader.URLs.each { println it }

    println "\ncurrent thread loader"
    this.class.classLoader.URLs.each { println it }

    println "\n===== Classpath END =====\n"
}

def protocol = "stdout"
def port = "12345"

if (args.length == 2) {
    protocol = args[0]
    port = args[1]
}

def args = ["-serport", port, "-protocol", protocol, "-d", "./target/testng-output", "./src/test/resources/testng-remote.xml"] as String[]
// Groovy 2.4 reports a missing org.testng.CommandLineArgs as MissingMethodException;
// invoke via reflection so Tester still sees NoClassDefFoundError for old TestNG jars.
def mainMethod = RemoteTestNG.class.getMethod("main", String[].class)
mainMethod.invoke(null, [args] as Object[])
