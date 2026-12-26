package com.beust.testng.xml;

/** A stub of TestNG 2.x for the tests. */
public class Parser {
  private final String m_file;

  public Parser(String file) {
    m_file = file;
  }

  public XmlSuite parse() {
    if ("unparsable".equals(m_file)) {
      throw new IllegalStateException("broken suite file");
    }
    return new XmlSuite(m_file);
  }
}
