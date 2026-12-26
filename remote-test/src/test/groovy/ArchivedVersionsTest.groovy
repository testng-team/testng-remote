import java.nio.file.Files
import java.security.MessageDigest

// Tests of the downloads of ArchivedVersions, with local files instead of the Internet Archive.

def directory = Files.createTempDirectory("ArchivedVersionsTest").toFile()

def getError(Closure action) {
    try {
        action()
    } catch (IOException e) {
        return e.message
    }
    return null
}

try {
    def good = new File(directory, "good")
    good.text = "the right content"
    def sha256 = MessageDigest.getInstance("SHA-256").digest(good.bytes).encodeHex().toString()
    // such as an error page with the status 200
    def wrong = new File(directory, "wrong")
    wrong.text = "<html>Try again later</html>"
    def zip = new File(directory, "testng.zip")
    def part = new File(directory, "testng.zip.part")

    assert getError { ArchivedVersions.download(wrong.toURI().toString(), zip, sha256) }?.contains("Wrong checksum")
    assert !zip.exists()
    assert !part.exists()

    // the failure does not prevent the next download
    ArchivedVersions.download(good.toURI().toString(), zip, sha256)
    assert zip.text == good.text
    assert !part.exists()

    // a wrong file that is already there: an error, without a download
    def cached = new File(directory, "testng-2.0.zip")
    cached.text = wrong.text
    assert getError { ArchivedVersions.getJar("2.0", directory) }?.contains("Delete the file")
    assert cached.text == wrong.text
} finally {
    directory.deleteDir()
}

println "ArchivedVersionsTest passed"
