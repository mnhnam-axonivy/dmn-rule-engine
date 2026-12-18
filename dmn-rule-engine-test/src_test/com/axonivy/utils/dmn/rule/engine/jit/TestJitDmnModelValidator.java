package com.axonivy.utils.dmn.rule.engine.jit;

import static com.axonivy.utils.dmn.rule.engine.DmnModels.discount;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.axonivy.utils.dmn.rule.engine.engine.entity.DmnMessage;
import com.axonivy.utils.dmn.rule.engine.utils.DmnMessageUtils.EngineTexts;

import ch.ivyteam.ivy.environment.IvyTest;

@IvyTest
class TestJitDmnModelValidator {

  private final JitDmnModelValidator validator = new JitDmnModelValidator();

  @Test
  void validate_acceptsTheModel() {
    assertThat(validator.validate(discount())).noneMatch(DmnMessage::isError);
  }

  @ParameterizedTest
  @MethodSource("com.axonivy.utils.dmn.rule.engine.DmnModels#invalid")
  void validate_rejectsWithReadableMessage(String dmn, String message) {
    var errors = validator.validate(dmn).stream().filter(DmnMessage::isError).map(DmnMessage::message).toList();

    assertThat(errors).anySatisfy(error -> assertThat(error).contains(message).doesNotStartWith(EngineTexts.PREFIX));
  }
}
