package com.axonivy.utils.rule.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.axonivy.utils.rule.engine.engine.RuleEngineClient;
import com.axonivy.utils.rule.engine.engine.exception.RuleEngineException;
import com.axonivy.utils.rule.engine.engine.internal.Engines;
import com.axonivy.utils.rule.engine.portal.RuleManagement;
import com.axonivy.utils.rule.engine.test.mock.MockDmnEngine;
import com.axonivy.utils.rule.engine.test.mock.TestStore;

import ch.ivyteam.ivy.bpm.exec.client.IvyProcessTest;

/** The internal JIT executor of the connector. */
@IvyProcessTest
class TestDmnEngines {

  private static final String DISCOUNT = TestStore.dmn("discount", "discount", "purchaseAmount", "type");

  @BeforeEach
  void setup() {
    MockDmnEngine.reset();
    Engines.forget();
    TestStore.clear();
  }

  @AfterEach
  void engineOfTheTests() {
    MockDmnEngine.reset();
  }

  @Test
  @SuppressWarnings("unchecked")
  void evaluatesWithTheInternalJitExecutor() {
    RuleEngine.engine(null);

    RuleEngineClient client = RuleEngine.client();
    assertThat(client.validate(DISCOUNT).valid()).as("the real engine of Apache KIE").isTrue();
    assertThat((Map<String, Object>) RuleManagement.info().result()).as("what the Portal shows")
        .containsEntry("engine", "INTERNAL_JIT").containsEntry("editable", true);
  }

  @Test
  void internalEngineFailure_becomesRuleEngineException() {
    MockDmnEngine.onEvaluate(call -> {
      throw new IllegalStateException("out of memory");
    });

    assertThatThrownBy(() -> RuleEngine.client().evaluate(DISCOUNT, Map.of()))
        .isExactlyInstanceOf(RuleEngineException.class).hasMessageContaining("out of memory");
  }
}
