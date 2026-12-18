package com.axonivy.utils.dmn.rule.engine;

import static com.axonivy.utils.dmn.rule.engine.DmnModels.NO_DMN;
import static com.axonivy.utils.dmn.rule.engine.DmnModels.TWO_DECISIONS;
import static com.axonivy.utils.dmn.rule.engine.DmnModels.discount;
import static com.axonivy.utils.dmn.rule.engine.utils.DmnMessageUtils.hasErrors;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.axonivy.utils.dmn.rule.engine.engine.DmnEngine;
import com.axonivy.utils.dmn.rule.engine.engine.DmnResult;
import com.axonivy.utils.dmn.rule.engine.engine.RuleEngineClient;
import com.axonivy.utils.dmn.rule.engine.engine.entity.DmnMessage;
import com.axonivy.utils.dmn.rule.engine.engine.exception.RuleEngineException;
import com.axonivy.utils.dmn.rule.engine.engine.exception.RuleEngineException.ErrorCode;

import ch.ivyteam.ivy.environment.IvyTest;

@IvyTest
class TestDmnEngines {

  @Test
  void client_usesTheJitEngine() {
    var client = RuleEngine.client();
    Map<String, Object> input = Map.of("purchaseAmount", 1200, "type", "Gold", "country", "DE");

    var decision = client.evaluate(discount(), input).decision("discount").orElseThrow();

    assertThat(hasErrors(client.validate(discount()))).isFalse();
    assertThat(hasErrors(client.validate(NO_DMN))).isTrue();
    assertThat(decision.result()).hasToString("15");
  }

  @Test
  void missingInput_failsOnlyTheDecisionThatNeedsIt() {
    var result = RuleEngine.client().evaluate(TWO_DECISIONS, Map.of("a", 2));

    var doubled = result.decision("doubled").orElseThrow();
    var tripled = result.decision("tripled").orElseThrow();
    assertThat(doubled.succeeded()).isTrue();
    assertThat(doubled.result()).isEqualTo(4);
    assertThat(tripled.succeeded()).isFalse();
    assertThat(tripled.messages()).extracting(DmnMessage::message)
        .anySatisfy(message -> assertThat(message).contains("Required dependency 'b' not found"));
  }

  @Test
  void replacedEngine_isUsedUntilReset() {
    var replaced = new DmnResult(List.of(), List.of());
    RuleEngine.engine(engine(() -> replaced));
    try {
      assertThat(RuleEngine.client().evaluate(discount(), Map.of())).isSameAs(replaced);
    } finally {
      RuleEngine.engine(null);
    }
    assertThat(RuleEngine.client().evaluate(discount(), Map.of()).decisionNames()).containsExactly("discount");
  }

  @ParameterizedTest
  @MethodSource("failingEngines")
  void failingEngine_throwsRuleEngineException(DmnEngine engine, ErrorCode code, String message) {
    var client = RuleEngineClient.builder().engine(engine).build();

    assertThatThrownBy(() -> client.evaluate(NO_DMN, Map.of())).hasMessageContaining(message)
        .isInstanceOfSatisfying(RuleEngineException.class, ex -> assertThat(ex.code()).isEqualTo(code));
  }

  @SuppressWarnings("unused")
  static Stream<Arguments> failingEngines() {
    return Stream.of(
        argumentSet("broken", engine(() -> {
          throw new IllegalStateException("out of memory");
        }), null, "out of memory"),
        argumentSet("invalid model", engine(() -> {
          throw new RuleEngineException(ErrorCode.INVALID_MODEL, "no DMN", null);
        }), ErrorCode.INVALID_MODEL, "no DMN"));
  }

  private static DmnEngine engine(Supplier<DmnResult> evaluate) {
    return new DmnEngine() {

      @Override
      public List<DmnMessage> validate(String dmn) {
        return List.of();
      }

      @Override
      public DmnResult evaluate(String dmn, Map<String, Object> input) {
        return evaluate.get();
      }
    };
  }
}
