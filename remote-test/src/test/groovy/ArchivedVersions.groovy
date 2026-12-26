import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.zip.ZipFile

/**
 * The TestNG versions that are not on Maven Central. The Internet Archive has the zip files that testng.org offered.
 * The checksums make sure that the tests always run the same files.
 */
class ArchivedVersions {

    private static final Map<String, Map<String, String>> ZIPS = [
            "2.0": [url   : "https://web.archive.org/web/20070724063046id_/http://testng.org/testng-2.0.zip",
                    sha256: "2652a2e31ebe9c7f8ad11b79ffa5141a7bd020a69435ac71c4d7c10ddfc127c6"],
            "2.1": [url   : "https://web.archive.org/web/20070724062827id_/http://testng.org/testng-2.1.zip",
                    sha256: "d41cc13521909f200dc756647dc28ffe9c5a8bf748a4c5293e7e696378295342"],
            "2.4": [url   : "https://web.archive.org/web/20070621105902id_/http://testng.org/testng-2.4.zip",
                    sha256: "fcecb618be0bcb22c7c415218740e820e75b0d3b4883d00c7d881dcb7825601b"],
            "4.0": [url   : "https://web.archive.org/web/20051212124835id_/http://testng.org:80/testng-4.0.zip",
                    sha256: "e68d47f29859b2907537158aeab3b9bd8920a388b55a1cf5027dd5f3cca5f777"],
    ]

    static final Set<String> VERSIONS = ZIPS.keySet()

    /** Returns the jar for Java 5, and downloads it if the directory does not have the zip file yet. */
    static File getJar(String version, File directory) {
        directory.mkdirs()
        def zip = new File(directory, "testng-${version}.zip")
        if (!zip.exists()) {
            download(ZIPS[version].url, zip, ZIPS[version].sha256)
        } else if (sha256(zip) != ZIPS[version].sha256) {
            throw new IOException("Wrong checksum for ${zip}: ${sha256(zip)}. Delete the file to download it again.")
        }

        def jar = new File(directory, "testng-${version}-jdk15.jar")
        new ZipFile(zip).withCloseable { content ->
            def entry = content.getEntry(jar.name)
            Files.copy(content.getInputStream(entry), jar.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        return jar
    }

    private static String sha256(File file) {
        return MessageDigest.getInstance("SHA-256").digest(file.bytes).encodeHex().toString()
    }

    /** Creates the file only if the download has the right checksum, so that the next run can try again. */
    static void download(String url, File file, String expectedSha256) {
        println "downloading ${url}"
        def part = new File(file.path + ".part")
        def connection = new URL(url).openConnection()
        connection.connectTimeout = 30_000
        connection.readTimeout = 60_000
        try {
            connection.inputStream.withCloseable {
                Files.copy(it, part.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            if (sha256(part) != expectedSha256) {
                throw new IOException("Wrong checksum for ${url}: ${sha256(part)}")
            }
            Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } finally {
            part.delete()
        }
    }
}
