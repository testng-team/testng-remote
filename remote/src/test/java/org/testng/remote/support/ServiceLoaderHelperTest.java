package org.testng.remote.support;

import org.testng.Assert;
import org.testng.annotations.Test;
import org.testng.remote.IRemoteTestNG;
import org.testng.shaded.osgi.framework.Version;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.regex.Pattern;

public class ServiceLoaderHelperTest {

  public static class Low implements RemoteTestNGFactory {
    @Override
    public boolean accept(Version version) {
      return true;
    }

    @Override
    public IRemoteTestNG createRemoteTestNG() {
      return null;
    }

    @Override
    public int getOrder() {
      return 1;
    }
  }

  public static class High extends Low {
    @Override
    public int getOrder() {
      return 2;
    }
  }

  @Test
  public void fallbackScanPicksTheHighestOrder() throws Exception {
    Assert.assertEquals(scan(Low.class.getName(), High.class.getName()), High.class.getName());
  }

  @Test
  public void fallbackScanSkipsABrokenFactory() throws Exception {
    Assert.assertEquals(scan(Low.class.getName(), "no.such.Factory", High.class.getName()),
        High.class.getName());
  }

  // Runs getFirstQuietly(null) over a testng-remote jar listing the providers.
  private static String scan(String... providers) throws Exception {
    Path jar = Files.createTempFile("testng-remote", ".jar");
    try {
      try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
        out.putNextEntry(new JarEntry("META-INF/services/" + RemoteTestNGFactory.class.getName()));
        out.write(String.join("\n", providers).getBytes(StandardCharsets.UTF_8));
        out.closeEntry();
      }
      List<URL> urls = new ArrayList<>();
      urls.add(jar.toUri().toURL());
      String classPath = System.getProperty("surefire.test.class.path",
          System.getProperty("java.class.path"));
      for (String entry : classPath.split(Pattern.quote(File.pathSeparator))) {
        urls.add(new File(entry).toURI().toURL());
      }
      try (URLClassLoader loader = new URLClassLoader(urls.toArray(new URL[0]),
          ClassLoader.getPlatformClassLoader())) {
        Class<?> helper = loader.loadClass(ServiceLoaderHelper.class.getName());
        Class<?> version = loader.loadClass(Version.class.getName());
        Object factory = helper.getMethod("getFirstQuietly", version)
            .invoke(null, new Object[] {null});
        return factory.getClass().getName();
      }
    } finally {
      Files.deleteIfExists(jar);
    }
  }
}
