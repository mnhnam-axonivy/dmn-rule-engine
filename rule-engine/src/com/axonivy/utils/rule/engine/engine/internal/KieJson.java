package com.axonivy.utils.rule.engine.engine.internal;

import java.util.List;
import java.util.Map;

import com.axonivy.utils.rule.engine.engine.DmnResult;
import com.axonivy.utils.rule.engine.engine.entity.Message;

/**
 * The JSON of the DMN engines of Apache KIE. The JIT executor (<code>/jitdmn/dmnresult</code>) and a decision service
 * (<code>/{model}/dmnresult</code>) answer the same result; <code>/jitdmn/validate</code> answers findings.
 */
public final class KieJson {

  private static final String ENGINE_PREFIX = "DMN: ";
  private static final String NO_FILE = "of DMN file: null - ";
  private static final String READABLE_NO_FILE = "of the DMN file: ";

  private KieJson() {}

  /** What <code>/jitdmn/dmnresult</code> of the JIT executor takes: the DMN file and the input of its decisions. */
  public record JitRequest(String model, Map<String, Object> context) {}

  public record Result(List<DecisionResult> decisionResults, List<Finding> messages) {}

  public record DecisionResult(String decisionName, Object result, List<Finding> messages, String evaluationStatus) {}

  public record Finding(String severity, String message, String messageType, String sourceId) {}

  public static DmnResult toResult(Result result) {
    var decisions = listOf(result == null ? null : result.decisionResults()).stream()
        .map(decision -> new DmnResult.Decision(decision.decisionName(), decision.result(),
            decision.evaluationStatus(), messages(decision.messages())))
        .toList();
    return new DmnResult(decisions, messages(result == null ? null : result.messages()));
  }

  public static List<Message> messages(List<Finding> findings) {
    return listOf(findings).stream().map(KieJson::message).distinct().toList();
  }

  private static Message message(Finding finding) {
    return new Message(severity(finding.severity()), readable(finding.message()), finding.messageType(),
        finding.sourceId());
  }

  /** The engine answers ERROR, WARN or INFO; a finding without severity is taken as an error. */
  private static String severity(String severity) {
    return severity == null || severity.isBlank() ? Message.ERROR : severity;
  }

  private static String readable(String text) {
    if (text == null) {
      return "";
    }
    String readable = text.strip();
    if (readable.startsWith(ENGINE_PREFIX)) {
      readable = readable.substring(ENGINE_PREFIX.length());
    }
    return readable.replace(NO_FILE, READABLE_NO_FILE);
  }

  private static <T> List<T> listOf(List<T> list) {
    return list == null ? List.of() : list;
  }
}
