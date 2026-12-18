package com.axonivy.utils.dmn.rule.engine.utils;

/** Paths of fields for messages, e.g. <code>positions[0].city</code>; empty for the value itself. */
public final class FieldPathUtils {

  private FieldPathUtils() {}

  public static String join(String path, String name) {
    return path.isEmpty() ? name : path + "." + name;
  }

  public static String element(String path, int index) {
    return path + "[" + index + "]";
  }

  /** @return e.g. <code> in 'customer.birthday'</code>; nothing for an empty path */
  public static String at(String path) {
    return path.isEmpty() ? "" : " in '" + path + "'";
  }
}
