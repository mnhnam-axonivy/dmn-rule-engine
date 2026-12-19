package com.axonivy.utils.dmn.rule.engine.mapping;

import java.util.regex.Pattern;

import org.kie.dmn.feel.parser.feel11.FEELParser;

/** New DMN Rule names an input like its field, and a field named like a word of FEEL with the suffix "_". */
public final class FeelNames {

  private static final Pattern WORD = Pattern.compile("[A-Za-z]+");
  private static final String RESERVED_SUFFIX = "_";

  private FeelNames() {}

  /** @return whether it is a word of FEEL, e.g. <code>function</code>, which Apache KIE refuses as a name */
  public static boolean isReserved(String name) {
    return name != null && WORD.matcher(name).matches() && !FEELParser.isVariableNameValid(name);
  }

  /** @return e.g. <code>function</code> for <code>function_</code> */
  public static String toFieldName(String feelName) {
    if (feelName != null && feelName.endsWith(RESERVED_SUFFIX)) {
      var stripped = feelName.substring(0, feelName.length() - RESERVED_SUFFIX.length());
      if (isReserved(stripped)) {
        return stripped;
      }
    }
    return feelName;
  }
}
