package com.axonivy.utils.dmn.rule.engine.jit;

import static com.axonivy.utils.dmn.rule.engine.DmnModels.NO_DMN;
import static com.axonivy.utils.dmn.rule.engine.DmnModels.discount;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import com.axonivy.utils.dmn.rule.engine.engine.entity.DmnMessage;
import com.axonivy.utils.dmn.rule.engine.engine.exception.RuleEngineException;
import com.axonivy.utils.dmn.rule.engine.engine.exception.RuleEngineException.ErrorCode;
import com.axonivy.utils.dmn.rule.engine.utils.DmnMessageUtils.EngineTexts;

import ch.ivyteam.ivy.environment.IvyTest;

@IvyTest
class TestJitDmnEngine {

  private final JitDmnEngine engine = JitDmnEngine.instance();

  @Test
  void validate_checksTheModel() {
    assertThat(engine.validate(discount())).noneMatch(DmnMessage::isError);
    assertThat(engine.validate(NO_DMN)).anyMatch(DmnMessage::isError);
    assertThat(engine.validate(null)).anyMatch(DmnMessage::isError);
  }

  @ParameterizedTest
  @CsvSource(textBlock = """
      1200, Gold,   DE, 15
      1200, Silver, DE, 10
      700,  Gold,   CH, 8
      700,  Silver, DE, 5
      100,  Gold,   CH, 2
      100,  Bronze, DE, 0
      """)
  void evaluate_decidesByTheTable(int purchaseAmount, String type, String country, String discount) {
    Map<String, Object> input = Map.of("purchaseAmount", purchaseAmount, "type", type, "country", country);

    var decision = engine.evaluate(discount(), input).decision("discount").orElseThrow();

    assertThat(decision.succeeded()).as(decision.messages().toString()).isTrue();
    assertThat(decision.result()).hasToString(discount);
  }

  @Test
  void evaluate_takesOnlyTheInputsOfTheModel() {
    Map<String, Object> input = Map.of("purchaseAmount", 1200, "type", "Gold", "country", "DE", "discount", 99);

    var decision = engine.evaluate(discount(), input).decision("discount").orElseThrow();

    assertThat(decision.succeeded()).isTrue();
    assertThat(decision.result()).hasToString("15");
  }

  @ParameterizedTest
  @MethodSource("com.axonivy.utils.dmn.rule.engine.DmnModels#unreadable")
  void evaluate_rejectsAsInvalidModel(String dmn) {
    assertThatThrownBy(() -> engine.evaluate(dmn, Map.of()))
        .hasMessageNotContaining(EngineTexts.PREFIX)
        .isInstanceOfSatisfying(RuleEngineException.class,
            ex -> assertThat(ex.code()).isEqualTo(ErrorCode.INVALID_MODEL));
  }
}
