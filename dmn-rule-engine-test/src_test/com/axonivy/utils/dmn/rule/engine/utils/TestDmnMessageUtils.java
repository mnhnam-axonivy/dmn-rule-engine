package com.axonivy.utils.dmn.rule.engine.utils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.kie.dmn.api.core.DMNMessage;
import org.kie.dmn.api.core.DMNMessageType;
import org.kie.dmn.core.impl.DMNMessageImpl;
import org.kie.dmn.model.v1_5.TDecision;

import com.axonivy.utils.dmn.rule.engine.engine.entity.DmnMessage;
import com.axonivy.utils.dmn.rule.engine.engine.entity.DmnMessage.Severity;

class TestDmnMessageUtils {

  @ParameterizedTest
  @CsvSource(textBlock = """
      ERROR, ERROR
      WARN,  WARN
      INFO,
      TRACE,
      """)
  void fromKie_keepsOnlyErrorsAndWarnings(DMNMessage.Severity level, Severity severity) {
    var messages = DmnMessageUtils.fromKie(List.of(message(level)));

    List<Severity> expected = severity == null ? List.of() : List.of(severity);
    assertThat(messages).extracting(DmnMessage::severity).containsExactlyElementsOf(expected);
  }

  @Test
  void fromKie_convertsEachMessageOnce() {
    var duplicates = List.of(message(DMNMessage.Severity.ERROR), message(DMNMessage.Severity.ERROR));

    var messages = DmnMessageUtils.fromKie(duplicates);

    assertThat(messages).containsExactly(new DmnMessage(Severity.ERROR,
        "Required input 'country' not found (DMN id: _discount, The referenced node was not found)",
        "REQ_NOT_FOUND", "_discount"));
  }

  @ParameterizedTest
  @MethodSource("severities")
  void hasErrors_onlyWithAnError(List<Severity> severities, boolean hasErrors) {
    var messages = severities.stream().map(severity -> new DmnMessage(severity, "text", null, null)).toList();

    assertThat(DmnMessageUtils.hasErrors(messages)).isEqualTo(hasErrors);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', nullValues = "null", textBlock = """
      DMN: Cannot find the declaration | Cannot find the declaration
      '  DMN: padded  '                | padded
      Error of DMN file: null - line 3 | Error of the DMN file: line 3
      Already readable                 | Already readable
      null                             | ''
      """)
  void readable(String text, String readable) {
    assertThat(DmnMessageUtils.readable(text)).isEqualTo(readable);
  }

  @SuppressWarnings("unused")
  static Stream<Arguments> severities() {
    return Stream.of(
        argumentSet("no messages", List.of(), false),
        argumentSet("warnings", List.of(Severity.WARN), false),
        argumentSet("an error", List.of(Severity.WARN, Severity.ERROR), true));
  }

  private static DMNMessage message(DMNMessage.Severity severity) {
    var decision = new TDecision();
    decision.setId("_discount");
    return new DMNMessageImpl(severity, "Required input 'country' not found", DMNMessageType.REQ_NOT_FOUND, decision);
  }
}
