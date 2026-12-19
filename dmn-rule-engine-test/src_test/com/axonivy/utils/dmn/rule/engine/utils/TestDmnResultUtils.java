package com.axonivy.utils.dmn.rule.engine.utils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;
import static org.kie.dmn.api.core.DMNDecisionResult.DecisionEvaluationStatus.FAILED;
import static org.kie.dmn.api.core.DMNDecisionResult.DecisionEvaluationStatus.SUCCEEDED;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.kie.dmn.api.core.DMNMessage;
import org.kie.dmn.api.core.DMNMessageType;
import org.kie.dmn.core.impl.DMNDecisionResultImpl;
import org.kie.dmn.core.impl.DMNMessageImpl;
import org.kie.dmn.core.impl.DMNResultImpl;

import com.axonivy.utils.dmn.rule.engine.engine.DmnResult.Decision;

class TestDmnResultUtils {

  @Test
  void fromKie_takesEveryDecisionAndMessage() {
    DMNMessage missingInput = new DMNMessageImpl(DMNMessage.Severity.ERROR, "Required input 'country' not found",
        DMNMessageType.REQ_NOT_FOUND, null);
    var result = new DMNResultImpl(null);
    result.addDecisionResult(
        new DMNDecisionResultImpl("_discount", "discount", SUCCEEDED, new BigDecimal("15"), List.of()));
    result.addDecisionResult(new DMNDecisionResultImpl("_rate", "rate", FAILED, null, List.of(missingInput)));
    result.addMessage(missingInput);

    var dmnResult = DmnResultUtils.fromKie(result);

    var messages = DmnMessageUtils.fromKie(List.of(missingInput));
    assertThat(dmnResult.decisions()).containsExactlyInAnyOrder(
        new Decision("discount", 15, "SUCCEEDED", List.of()),
        new Decision("rate", null, "FAILED", messages));
    assertThat(dmnResult.messages()).isEqualTo(messages);
  }

  @ParameterizedTest
  @MethodSource("results")
  void fromKie_givesTheResultAsJson(Object result, Object json) {
    var kie = new DMNResultImpl(null);
    kie.addDecisionResult(new DMNDecisionResultImpl("_discount", "discount", SUCCEEDED, result, List.of()));

    var decision = DmnResultUtils.fromKie(kie).decision("discount").orElseThrow();

    assertThat(decision.result()).isEqualTo(json);
  }

  @SuppressWarnings("unused")
  static Stream<Arguments> results() {
    return Stream.of(
        argumentSet("whole number", new BigDecimal("15"), 15),
        argumentSet("decimal", new BigDecimal("2.5"), new BigDecimal("2.5")),
        argumentSet("text", "Gold", "Gold"),
        argumentSet("date", LocalDate.of(2026, 12, 18), "2026-12-18"),
        argumentSet("context", Map.of("discount", new BigDecimal("15")), Map.of("discount", 15)),
        argumentSet("list", List.of(new BigDecimal("1"), new BigDecimal("2")), List.of(1, 2)),
        argumentSet("array", new int[] {1, 2}, List.of(1, 2)),
        argumentSet("array in a context", Map.of("tags", new String[] {"a", "b"}), Map.of("tags", List.of("a", "b"))),
        argumentSet("arrays in a list", List.of(new String[] {"a"}, new String[] {"b"}),
            List.of(List.of("a"), List.of("b"))),
        argumentSet("none", null, null));
  }
}
