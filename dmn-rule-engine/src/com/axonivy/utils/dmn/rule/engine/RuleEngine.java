package com.axonivy.utils.dmn.rule.engine;

import com.axonivy.utils.dmn.rule.engine.engine.DmnEngine;
import com.axonivy.utils.dmn.rule.engine.engine.RuleEngineClient;
import com.axonivy.utils.dmn.rule.engine.engine.internal.Engines;

public final class RuleEngine {

  private static volatile DmnEngine engine;

  private RuleEngine() {}

  public static RuleEngineClient client() {
    var replacement = engine;
    if (replacement != null) {
      return RuleEngineClient.builder().engine(replacement).build();
    }
    return Engines.client();
  }

  public static void engine(DmnEngine replacement) {
    engine = replacement;
  }
}
