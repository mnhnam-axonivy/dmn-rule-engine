package com.axonivy.utils.dmn.rule.engine.mapping;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class TestFeelNames {

  @ParameterizedTest
  @ValueSource(strings = {"and", "between", "else", "every", "external", "false", "for", "function", "if", "in",
      "instance", "not", "null", "of", "or", "return", "satisfies", "some", "then", "true"})
  void isReserved_wordsOfFeel(String word) {
    assertThat(FeelNames.isReserved(word)).isTrue();
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"customer", "orderAmount", "inside", "date", "x$", "1", "true love", " "})
  void isReserved_notOtherNames(String name) {
    assertThat(FeelNames.isReserved(name)).isFalse();
  }

  @ParameterizedTest
  @CsvSource(textBlock = """
      function_, function
      amount_,   amount_
      amount,    amount
      """)
  void toFieldName(String feelName, String fieldName) {
    assertThat(FeelNames.toFieldName(feelName)).isEqualTo(fieldName);
  }
}
