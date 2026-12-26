package com.beust.testng.xml;

/** A stub of TestNG 2.x for the tests. */
public class Parser {
  private final String m_file;

  public Parser(String file) {
    m_file = file;
  }

  public XmlSuite parse() {
    return new XmlSuite(m_file);
  }
}
