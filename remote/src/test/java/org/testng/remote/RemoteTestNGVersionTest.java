package org.testng.remote;

import org.testng.Assert;
import org.testng.TestNG;
import org.testng.annotations.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.regex.Pattern;

public class RemoteTestNGVersionTest {

  private static final String POM = "META-INF/maven/org.testng/testng/pom.properties";
  private static final String MANIFEST = "META-INF/MANIFEST.MF";

  @Test
  public void detectsTheTestNgJarThatSuppliedTheTestNgClasses() throws Exception {
    Path fakeJar = Files.createTempFile("testng-6.9.10", ".jar");
    try {
      writeFakeTestNGJar(fakeJar);
      // The fake jar comes first, so only the lookup in TestNG's own jar finds 6.5.1.
      assertDetected("6.5.1", fakeJar.toUri().toURL(), codeSource(TestNG.class));
    } finally {
      Files.deleteIfExists(fakeJar);
    }
  }

  @Test
  public void readsTheManifestOfTheLoadedJarBeforeScanningTheClasspath() throws Exception {
    assertDetectedFromRebuiltJar("6.8.0", ".jar",
        Map.of(MANIFEST, manifest("Specification-Title: testng", "Specification-Version: 6.8")));
  }

  @Test
  public void reads613Manifest() throws Exception {
    assertDetectedFromRebuiltJar("6.13.1", ".jar",
        Map.of(MANIFEST, manifest("Bundle-SymbolicName: testng", "Bundle-Version: 6.13.1")));
  }

  @Test
  public void readsTheLoadedJarWhateverItsExtension() throws Exception {
    assertDetectedFromRebuiltJar("6.8.0", ".zip",
        Map.of(MANIFEST, manifest("Specification-Title: testng", "Specification-Version: 6.8")));
  }

  @Test
  public void skipsPomWithoutVersion() throws Exception {
    assertDetectedFromRebuiltJar("6.8.0", ".jar",
        Map.of(POM, "artifactId=testng\n".getBytes(StandardCharsets.ISO_8859_1),
            MANIFEST, manifest("Specification-Title: testng", "Specification-Version: 6.8")));
  }

  @Test
  public void usesVersionClassFromElsewhereWhenTheLoadedJarHasNoMetadata() throws Exception {
    Path versionJar = Files.createTempFile("version", ".jar");
    Path testngJar = Files.createTempFile("testng", ".jar");
    try {
      try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(versionJar))) {
        put(out, "org/testng/internal/Version.class", versionClassBytes("6.9.10"));
      }
      rebuildTestNGJar(testngJar, Map.of());
      assertDetected("6.9.10", versionJar.toUri().toURL(), testngJar.toUri().toURL());
    } finally {
      Files.deleteIfExists(versionJar);
      Files.deleteIfExists(testngJar);
    }
  }

  private static void assertDetectedFromRebuiltJar(String expected, String suffix,
      Map<String, byte[]> metadata) throws Exception {
    Path jar = Files.createTempFile("testng", suffix);
    try {
      rebuildTestNGJar(jar, metadata);
      assertDetected(expected, jar.toUri().toURL());
    } finally {
      Files.deleteIfExists(jar);
    }
  }

  private static void assertDetected(String expected, URL... first) throws Exception {
    try (URLClassLoader loader = mixedClassLoader(first)) {
      Class<?> remoteTestNG = Class.forName("org.testng.remote.RemoteTestNG", true, loader);
      Method getVersion = remoteTestNG.getDeclaredMethod("getTestNGVersion");
      getVersion.setAccessible(true);

      Assert.assertEquals(getVersion.invoke(null).toString(), expected);
    }
  }

  // TestNG 6.5.1 classes with the given metadata instead of its own.
  private static void rebuildTestNGJar(Path jar, Map<String, byte[]> metadata)
      throws Exception {
    try (JarFile source = new JarFile(new File(codeSource(TestNG.class).toURI()));
         JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
      for (JarEntry entry : Collections.list(source.entries())) {
        if (entry.getName().startsWith("org/testng/") && !entry.isDirectory()) {
          try (InputStream in = source.getInputStream(entry)) {
            put(out, entry.getName(), in.readAllBytes());
          }
        }
      }
      for (Map.Entry<String, byte[]> e : metadata.entrySet()) {
        put(out, e.getKey(), e.getValue());
      }
    }
  }

  private static byte[] manifest(String... attributes) {
    return ("Manifest-Version: 1.0\r\n" + String.join("\r\n", attributes) + "\r\n\r\n")
        .getBytes(StandardCharsets.ISO_8859_1);
  }

  private static URLClassLoader mixedClassLoader(URL... first) throws Exception {
    List<URL> urls = new ArrayList<URL>();
    // RemoteTestNG must win over the copy bundled in TestNG 6.5.1.
    urls.add(codeSource(RemoteTestNG.class));
    Collections.addAll(urls, first);

    String classPath = System.getProperty("surefire.test.class.path");
    if (classPath == null) {
      classPath = System.getProperty("java.class.path");
    }
    for (String entry : classPath.split(Pattern.quote(File.pathSeparator))) {
      if (!entry.isEmpty()) {
        urls.add(new File(entry).toURI().toURL());
      }
    }

    return new URLClassLoader(urls.toArray(new URL[0]), ClassLoader.getPlatformClassLoader());
  }

  private static URL codeSource(Class<?> type) {
    URL location = type.getProtectionDomain().getCodeSource().getLocation();
    Assert.assertNotNull(location, type.getName());
    return location;
  }

  private static void writeFakeTestNGJar(Path jar) throws IOException {
    try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
      put(out, "org/testng/internal/Version.class", versionClassBytes("6.9.10"));
      put(out, "META-INF/maven/org.testng/testng/pom.properties",
          "version=6.9.10\n".getBytes(StandardCharsets.ISO_8859_1));
      put(out, "META-INF/MANIFEST.MF",
          ("Manifest-Version: 1.0\r\n"
              + "Specification-Title: testng\r\n"
              + "Specification-Version: 6.9.10\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
    }
  }

  private static void put(JarOutputStream jar, String name, byte[] content) throws IOException {
    jar.putNextEntry(new JarEntry(name));
    jar.write(content);
    jar.closeEntry();
  }

  // Minimal org.testng.internal.Version with public static final String VERSION.
  private static byte[] versionClassBytes(String version) throws IOException {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    DataOutputStream out = new DataOutputStream(bytes);
    out.writeInt(0xCAFEBABE);
    out.writeShort(0);
    out.writeShort(52);
    out.writeShort(15);

    out.writeByte(1);
    out.writeUTF("org/testng/internal/Version"); // 1
    out.writeByte(7);
    out.writeShort(1); // 2: Class
    out.writeByte(1);
    out.writeUTF("java/lang/Object"); // 3
    out.writeByte(7);
    out.writeShort(3); // 4: Class
    out.writeByte(1);
    out.writeUTF("VERSION"); // 5
    out.writeByte(1);
    out.writeUTF("Ljava/lang/String;"); // 6
    out.writeByte(1);
    out.writeUTF("ConstantValue"); // 7
    out.writeByte(1);
    out.writeUTF(version); // 8
    out.writeByte(8);
    out.writeShort(8); // 9: String
    out.writeByte(1);
    out.writeUTF("<init>"); // 10
    out.writeByte(1);
    out.writeUTF("()V"); // 11
    out.writeByte(1);
    out.writeUTF("Code"); // 12
    out.writeByte(12);
    out.writeShort(10);
    out.writeShort(11); // 13: NameAndType
    out.writeByte(10);
    out.writeShort(4);
    out.writeShort(13); // 14: Methodref

    out.writeShort(0x0021);
    out.writeShort(2);
    out.writeShort(4);
    out.writeShort(0);

    out.writeShort(1);
    out.writeShort(0x0019);
    out.writeShort(5);
    out.writeShort(6);
    out.writeShort(1);
    out.writeShort(7);
    out.writeInt(2);
    out.writeShort(9);

    out.writeShort(1);
    out.writeShort(0x0001);
    out.writeShort(10);
    out.writeShort(11);
    out.writeShort(1);
    out.writeShort(12);
    out.writeInt(17);
    out.writeShort(1);
    out.writeShort(1);
    out.writeInt(5);
    out.writeByte(0x2a);
    out.writeByte(0xb7);
    out.writeShort(14);
    out.writeByte(0xb1);
    out.writeShort(0);
    out.writeShort(0);

    out.writeShort(0);
    out.flush();
    return bytes.toByteArray();
  }
}
