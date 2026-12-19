package com.axonivy.utils.dmn.rule.engine.utils;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
    var stub = MarshallingStubUtils.stubDMNResult(withoutArrays(result), String::valueOf);
    if (stub == null) {
      return null;
    }
    var json = JsonUtils.toJson(stub);
    return JsonUtils.fromJson(json, Object.class);
  }

  /** KIE's stub fails on Java arrays, which a decision can return, e.g. from an input of type Any. */
  private static Object withoutArrays(Object value) {
    if (value != null && value.getClass().isArray()) {
      return listOf(value);
    }
    if (value instanceof Map<?, ?> map) {
      var copy = new LinkedHashMap<Object, Object>();
      map.forEach((key, item) -> copy.put(key, withoutArrays(item)));
      return copy;
    }
    if (value instanceof Collection<?> items) {
      return items.stream().map(DmnResultUtils::withoutArrays).toList();
    }
    return value;
  }

  private static List<Object> listOf(Object array) {
    var list = new ArrayList<Object>();
    for (int index = 0; index < Array.getLength(array); index++) {
      list.add(withoutArrays(Array.get(array, index)));
    }
    return list;
  }
}
