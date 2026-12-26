package com.beust.testng.xml;

/** A stub of TestNG 2.x for the tests. */
public class XmlSuite {
  private final String m_name;

  XmlSuite(String name) {
    m_name = name;
  }

  public String getName() {
    return m_name;
  }

  public java.util.List<XmlTest> getTests() {
    return java.util.Collections.singletonList(new XmlTest());
  }
}
