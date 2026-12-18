package com.axonivy.utils.dmn.rule.engine.utils;

import org.kie.dmn.api.core.DMNDecisionResult;
import org.kie.dmn.api.core.DMNResult;
import org.kie.dmn.core.internal.utils.MarshallingStubUtils;

import com.axonivy.utils.dmn.rule.engine.engine.DmnResult;

public final class DmnResultUtils {

  private DmnResultUtils() {}

  public static DmnResult fromKie(DMNResult result) {
    var decisions = result.getDecisionResults().stream().map(DmnResultUtils::decision).toList();
    var messages = DmnMessageUtils.fromKie(result.getMessages());
    return new DmnResult(decisions, messages);
  }

  private static DmnResult.Decision decision(DMNDecisionResult decision) {
    var result = asJson(decision.getResult());
    var status = decision.getEvaluationStatus().name();
    var messages = DmnMessageUtils.fromKie(decision.getMessages());
    return new DmnResult.Decision(decision.getDecisionName(), result, status, messages);
  }

  /** Through JSON, so that e.g. a whole number is an Integer, not a BigDecimal. */
  private static Object asJson(Object result) {
    var stub = MarshallingStubUtils.stubDMNResult(result, String::valueOf);
    if (stub == null) {
      return null;
    }
    var json = JsonUtils.toJson(stub);
    return JsonUtils.fromJson(json, Object.class);
  }
}
