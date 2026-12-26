package org.testng.remote;

import org.testng.Assert;
import org.testng.TestNG;
import org.testng.annotations.Test;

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
import javax.tools.ToolProvider;

public class RemoteTestNGVersionTest {

  private static final String POM = "META-INF/maven/org.testng/testng/pom.properties";
  private static final String MANIFEST = "META-INF/MANIFEST.MF";
  private static final String VERSION_CLASS = "org/testng/internal/Version.class";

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
    assertDetectedWithForeignVersion("6.9.10", "6.9.10", Map.of());
  }

  @Test
  public void prefersVersionClassInTheTestNgJar() throws Exception {
    assertDetectedFromRebuiltJar("6.9.10", ".jar",
        Map.of(VERSION_CLASS, versionClassBytes("6.9.10"),
            MANIFEST, manifest("Specification-Title: testng", "Specification-Version: 6.8")));
  }

  @Test
  public void skipsUnparsableMetadata() throws Exception {
    assertDetectedWithForeignVersion("6.14.3", "6.14.3",
        Map.of(POM, "version=unspecified\n".getBytes(StandardCharsets.ISO_8859_1)));
  }

  @Test
  public void skipsBlankMetadata() throws Exception {
    assertDetectedWithForeignVersion("6.14.3", "6.14.3",
        Map.of(MANIFEST, manifest("Specification-Title: testng", "Specification-Version: ")));
  }

  @Test
  public void scansTheClasspathWhenTheForeignVersionIsUnparsable() throws Exception {
    // 6.5.1 comes from the pom.properties of the jar on the test classpath.
    assertDetectedWithForeignVersion("6.5.1", "unspecified", Map.of());
  }

  @Test
  public void ignoresOtherJarsForASplitUnreleasedBuild() throws Exception {
    assertDetectedWithForeignVersion("null", "[WORKING]", Map.of());
    assertDetectedWithForeignVersion("6.12.0", "DEV-SNAPSHOT", Map.of());
  }

  @Test
  public void ignoresMainClassMetadataWhenVersionClassExists() throws Exception {
    assertDetectedWithForeignVersion("6.14.3", "6.14.3",
        Map.of(MANIFEST, manifest("Main-Class: org.testng.TestNG",
            "Implementation-Version: 0.10.1")));
  }

  @Test
  public void usesTheTestNgJarWhenVersionClassIsTooNewForTheJvm() throws Exception {
    byte[] tooNew = versionClassBytes("8.0.0");
    tooNew[7] = 99; // class file major version
    Path versionJar = Files.createTempFile("version", ".jar");
    try {
      writeJar(versionJar, Map.of(VERSION_CLASS, tooNew));
      assertDetected("6.5.1", codeSource(TestNG.class), versionJar.toUri().toURL());
    } finally {
      Files.deleteIfExists(versionJar);
    }
  }

  @Test
  public void classpathScanIgnoresThe613BundleName() throws Exception {
    Path loaded = Files.createTempFile("testng", ".jar");
    Path bundle613 = Files.createTempFile("testng-6.14.3", ".jar");
    Path bundle79 = Files.createTempFile("testng-7.9.0", ".jar");
    try {
      rebuildTestNGJar(loaded, Map.of());
      writeJar(bundle613,
          Map.of(MANIFEST, manifest("Bundle-SymbolicName: testng", "Bundle-Version: 6.14.3")));
      writeJar(bundle79,
          Map.of(MANIFEST, manifest("Bundle-SymbolicName: org.testng", "Bundle-Version: 7.9.0")));
      // Without the real TestNG jar, whose pom.properties would win.
      try (URLClassLoader loader = mixedClassLoader(codeSource(TestNG.class),
          loaded.toUri().toURL(), bundle613.toUri().toURL(), bundle79.toUri().toURL())) {
        assertDetected("7.9.0", loader);
      }
    } finally {
      Files.deleteIfExists(loaded);
      Files.deleteIfExists(bundle613);
      Files.deleteIfExists(bundle79);
    }
  }

  @Test
  public void leavesAWorkingBuildToTheNewestAdapter() throws Exception {
    // 6.5.1's jar is on the classpath, but it describes another TestNG.
    assertDetectedFromRebuiltJar("null", ".jar",
        Map.of(VERSION_CLASS, versionClassBytes("[WORKING]")));
  }

  @Test
  public void runsADevSnapshotWithoutMetadataAs612() throws Exception {
    assertDetectedFromRebuiltJar("6.12.0", ".jar",
        Map.of(VERSION_CLASS, versionClassBytes("DEV-SNAPSHOT")));
  }

  @Test
  public void readsADevSnapshotManifestFromAResourceDirectory() throws Exception {
    // #36: TestNG's own tests in an IDE, with resources apart from classes.
    Path jar = Files.createTempFile("testng", ".jar");
    Path resources = Files.createTempDirectory("resources");
    Path manifest = resources.resolve(MANIFEST);
    try {
      rebuildTestNGJar(jar, Map.of(VERSION_CLASS, versionClassBytes("DEV-SNAPSHOT")));
      Files.createDirectories(manifest.getParent());
      Files.write(manifest,
          manifest("Specification-Title: testng", "Specification-Version: 6.9.13-SNAPSHOT"));
      assertDetected("6.9.13", jar.toUri().toURL(), resources.toUri().toURL());
    } finally {
      for (Path p : List.of(manifest, manifest.getParent(), resources, jar)) {
        Files.deleteIfExists(p);
      }
    }
  }

  @Test
  public void readsTheManifestWhenThePomIsMalformed() throws Exception {
    assertDetectedWithForeignVersion("6.8.0", "6.14.3",
        Map.of(POM, "version=\\uZZZZ\n".getBytes(StandardCharsets.ISO_8859_1),
            MANIFEST, manifest("Specification-Title: testng", "Specification-Version: 6.8")));
  }

  @Test
  public void usesTheForeignVersionWhenTheMetadataIsUnreadable() throws Exception {
    assertDetectedWithForeignVersion("6.14.3", "6.14.3",
        Map.of(POM, "version=\\uZZZZ\n".getBytes(StandardCharsets.ISO_8859_1)));
  }

  @Test
  public void ignoresMetadataFromAClassPathEntry() throws Exception {
    Path other = Files.createTempFile("other", ".jar");
    try {
      writeJar(other, Map.of(POM, "version=6.9.10\n".getBytes(StandardCharsets.ISO_8859_1)));
      assertDetectedWithForeignVersion("6.8.0", "6.8",
          Map.of(MANIFEST, manifest("Class-Path: " + other.getFileName())));
    } finally {
      Files.deleteIfExists(other);
    }
  }

  @Test
  public void classpathScanSkipsAnUnreadableManifest() throws Exception {
    Path loaded = Files.createTempFile("testng", ".jar");
    Path bundle79 = Files.createTempFile("testng-7.9.0", ".jar");
    // A directory: the class loader rejects a jar with such a manifest.
    Path broken = Files.createTempDirectory("broken");
    Path manifest = broken.resolve(MANIFEST);
    try {
      rebuildTestNGJar(loaded, Map.of());
      writeJar(bundle79,
          Map.of(MANIFEST, manifest("Bundle-SymbolicName: org.testng", "Bundle-Version: 7.9.0")));
      Files.createDirectories(manifest.getParent());
      Files.writeString(manifest, "no header\r\n");
      try (URLClassLoader loader = mixedClassLoader(codeSource(TestNG.class),
          loaded.toUri().toURL(), broken.toUri().toURL(), bundle79.toUri().toURL())) {
        assertDetected("7.9.0", loader);
      }
    } finally {
      for (Path p : List.of(manifest, manifest.getParent(), broken, loaded, bundle79)) {
        Files.deleteIfExists(p);
      }
    }
  }

  // TestNG.class comes from a jar with the metadata, Version from another jar.
  @Test
  public void detectsAndRunsWithoutThePackageOrgTestng() throws Exception {
    // TestNG 2.0 and 2.1
    Path jar = Files.createTempFile("testng-2.0", ".jar");
    try {
      writeJar(jar, Map.of("com/beust/testng/TestNG.class",
          classBytes("com.beust.testng", "TestNG", "")));
      try (URLClassLoader loader = mixedClassLoader(codeSource(TestNG.class),
          jar.toUri().toURL())) {
        assertDetected("2.0.0", loader);
        ((Runnable) Class.forName(MessagesWithoutTestNG.class.getName(), true, loader)
            .getConstructor().newInstance()).run();
      }
    } finally {
      Files.deleteIfExists(jar);
    }
  }

  private static void assertDetectedWithForeignVersion(String expected, String version,
      Map<String, byte[]> metadata) throws Exception {
    Path versionJar = Files.createTempFile("version", ".jar");
    Path testngJar = Files.createTempFile("testng", ".jar");
    try {
      writeJar(versionJar, Map.of(VERSION_CLASS, versionClassBytes(version)));
      rebuildTestNGJar(testngJar, metadata);
      assertDetected(expected, versionJar.toUri().toURL(), testngJar.toUri().toURL());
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
    try (URLClassLoader loader = mixedClassLoader(null, first)) {
      assertDetected(expected, loader);
    }
  }

  private static void assertDetected(String expected, ClassLoader loader) throws Exception {
    Class<?> remoteTestNG = Class.forName("org.testng.remote.RemoteTestNG", true, loader);
    Method getVersion = remoteTestNG.getDeclaredMethod("getTestNGVersion");
    getVersion.setAccessible(true);

    Assert.assertEquals(String.valueOf(getVersion.invoke(null)), expected);
  }

  // TestNG 6.5.1 classes with the given metadata instead of its own.
  private static void rebuildTestNGJar(Path jar, Map<String, byte[]> metadata)
      throws Exception {
    try (JarFile source = new JarFile(new File(codeSource(TestNG.class).toURI()));
         JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
      for (JarEntry entry : Collections.list(source.entries())) {
        if (entry.getName().startsWith("org/testng/") && !entry.isDirectory()
            && !metadata.containsKey(entry.getName())) {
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

  private static URLClassLoader mixedClassLoader(URL excluded, URL... first) throws Exception {
    List<URL> urls = new ArrayList<URL>();
    // RemoteTestNG must win over the copy bundled in TestNG 6.5.1.
    urls.add(codeSource(RemoteTestNG.class));
    Collections.addAll(urls, first);

    String classPath = System.getProperty("surefire.test.class.path");
    if (classPath == null) {
      classPath = System.getProperty("java.class.path");
    }
    for (String entry : classPath.split(Pattern.quote(File.pathSeparator))) {
      URL url = new File(entry).toURI().toURL();
      if (!entry.isEmpty()
          && (excluded == null || !url.getPath().equals(excluded.getPath()))) {
        urls.add(url);
      }
    }

    return new URLClassLoader(urls.toArray(new URL[0]), ClassLoader.getPlatformClassLoader());
  }

  private static URL codeSource(Class<?> type) {
    URL location = type.getProtectionDomain().getCodeSource().getLocation();
    Assert.assertNotNull(location, type.getName());
    return location;
  }

  private static void writeFakeTestNGJar(Path jar) throws Exception {
    writeJar(jar, Map.of(
        VERSION_CLASS, versionClassBytes("6.9.10"),
        POM, "version=6.9.10\n".getBytes(StandardCharsets.ISO_8859_1),
        MANIFEST, manifest("Specification-Title: testng", "Specification-Version: 6.9.10")));
  }

  private static void writeJar(Path jar, Map<String, byte[]> entries) throws IOException {
    try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
      for (Map.Entry<String, byte[]> e : entries.entrySet()) {
        put(out, e.getKey(), e.getValue());
      }
    }
  }

  private static void put(JarOutputStream jar, String name, byte[] content) throws IOException {
    jar.putNextEntry(new JarEntry(name));
    jar.write(content);
    jar.closeEntry();
  }

  // org.testng.internal.Version declaring the given VERSION.
  private static byte[] versionClassBytes(String version) throws IOException {
    return classBytes("org.testng.internal", "Version",
        "public static final String VERSION = \"" + version + "\";");
  }

  private static byte[] classBytes(String packageName, String name, String body)
      throws IOException {
    Path dir = Files.createTempDirectory("classes");
    Path source = dir.resolve(name + ".java");
    Path compiled = dir.resolve(packageName.replace('.', '/')).resolve(name + ".class");
    try {
      Files.writeString(source,
          "package " + packageName + "; public class " + name + " { " + body + " }");
      int status = ToolProvider.getSystemJavaCompiler()
          .run(null, null, null, "-d", dir.toString(), source.toString());
      Assert.assertEquals(status, 0);
      return Files.readAllBytes(compiled);
    } finally {
      Files.deleteIfExists(source);
      for (Path p = compiled; !p.equals(dir); p = p.getParent()) {
        Files.deleteIfExists(p);
      }
      Files.deleteIfExists(dir);
    }
  }
}
