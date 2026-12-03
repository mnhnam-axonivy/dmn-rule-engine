package com.axonivy.utils.rule.engine.engine;

import java.util.Map;

/**
 * A DMN engine that holds its models, e.g. a decision service of Apache KIE built from the .dmn files: it evaluates a
 * model by its name. Its rules cannot be changed at runtime.
 */
public interface DecisionService {

  /**
   * @param model the name of the model as its file declares it: the attribute <code>name</code> of its definitions
   * @return the result of every decision of the model
   * @throws com.axonivy.utils.rule.engine.engine.exception.RuleEngineApiException MODEL_NOT_FOUND if the engine does
   *           not hold the model
   */
  DmnResult evaluate(String model, Map<String, Object> input);
}
