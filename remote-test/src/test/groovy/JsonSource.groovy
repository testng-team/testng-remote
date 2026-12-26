import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken

/** Receives the messages of the json protocol, one JSON object per line, without the code of testng-remote. */
class JsonSource implements Closeable {

    // a free port, so that a run never gets the events of another one
    private final ServerSocket server = new ServerSocket(0)

    int getPort() {
        return server.localPort
    }

    boolean hasCounts() {
        return true
    }

    List<Map> receive() {
        def messages = []
        server.accept().withCloseable { socket ->
            socket.inputStream.eachLine("UTF-8") { messages << parseMessage(it) }
        }
        return messages
    }

    @Override
    void close() {
        server.close()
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
}
