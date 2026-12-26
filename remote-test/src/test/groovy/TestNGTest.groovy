import org.testng.remote.RemoteTestNG;

// The test classes have their own files, because TestNG 2.0 and 2.1 have other annotations.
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
def suite = "testng-remote.xml"

if (args.length == 3) {
    protocol = args[0]
    port = args[1]
    suite = args[2]
}

// For these two protocols, an IDE gives only the port.
def connection = [object: ["-serport", port], string: ["-port", port]][protocol] ?: ["-serport", port, "-protocol", protocol]
def args = connection + ["-d", "./target/testng-output", "./src/test/resources/${suite}"] as String[]
// Groovy 2.4 reports a missing TestNG class as MissingMethodException;
// invoke via reflection so Tester still sees NoClassDefFoundError for old TestNG jars.
def mainMethod = RemoteTestNG.class.getMethod("main", String[].class)
mainMethod.invoke(null, [args] as Object[])
