package com.axonivy.utils.rule.engine.program.internal;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.axonivy.utils.rule.engine.dmn.DmnModelInfo;
import com.axonivy.utils.rule.engine.mapping.MappedType;
import com.axonivy.utils.rule.engine.mapping.StructureFit;

import ch.ivyteam.ivy.environment.Ivy;

/**
 * The results of the evaluated decisions, each written to the field its mapping names, in the Rule Mapping view of the
 * VS Code extension: the result of a decision, or a column of the one row its decision table gives. A result without
 * a mapping is not written.
 */
final class ResultMapping {

  private interface Errors {
    String NO_FIELD = "The result '%s' of the decision '%s' goes to %s, which is no field of the process data. Map a "
        + "field in the Rule Mapping view of the Business Rule Task '%s', e.g. in.order.discount.";
    String NOT_ONE_ROW = "The decision '%s' has the output columns %s, but its result is not one row of them: %s. The "
        + "Business Rule Task '%s' cannot fill a field per column from it.";
    String NOT_FITTING = "The result '%s' of the decision '%s' does not fit %s: %s. Map a field that can hold it in "
        + "the Rule Mapping view of the Business Rule Task '%s'.";
  }

  private interface Logs {
    String NOTHING_WRITTEN = "The Business Rule Task '%s' maps none of the results of %s: the decision was evaluated, "
        + "nothing was written. Map the results in its Rule Mapping view.";
    String NOT_FILLED = "The Business Rule Task '%s' writes the result '%s' of the decision '%s' to %s, which the rules "
        + "do not fill completely: %s.";
  }

  /** The type of a result that the model does not declare. */
  private static final MappedType NO_TYPE = new MappedType.Other(null);

  /**
   * Where a result goes.
   *
   * @param entry the entry of a structure that goes there; null for the whole result of the decision
   * @param field the declared type of the field
   */
  record Target(String decision, String entry, MappedType type, String expression, Type field) {}

  private final RuleTaskElement element;
  private final RuleSelection selection;
  private final DmnModelInfo info;

  ResultMapping(RuleTaskElement element, RuleSelection selection, DmnModelInfo info) {
    this.element = element;
    this.selection = selection;
    this.info = info;
  }

  /**
   * Before the evaluation: where each mapped result goes. Its mapping must be a field; a structure or a list must fit
   * the data class of its field, and a field of that data class the model does not have is a warning, logged once.
   */
  List<Target> targets(ProcessData data) {
    var targets = new ArrayList<Target>();
    for (var decision : selection.decisions(info)) {
      for (var output : decision.outputs()) {
        String expression = element.mapping(selection.outputKey(decision.name(), output.name()));
        if (expression != null) {
          targets.add(target(decision, output, expression, data));
        }
      }
    }
    targets.forEach(this::check);
    return targets;
  }

  /** A column of a row goes to its field as an entry; the one result of a decision as the whole result. */
  private Target target(DmnModelInfo.Decision decision, DmnModelInfo.Output output, String expression, ProcessData data) {
    Type field = data.fieldType(expression).orElseThrow(() -> RuleErrors.mapping(
        Errors.NO_FIELD.formatted(output.name(), decision.name(), expression, element.name())));
    MappedType type = output.mappedType() == null ? NO_TYPE : output.mappedType();
    String entry = decision.outputs().size() > 1 ? output.name() : null;
    return new Target(decision.name(), entry, type, expression, field);
  }

  /**
   * @param targets where the results go, see {@link #targets}
   * @param results the results of the evaluated decisions by their names
   */
  void write(List<Target> targets, Map<String, Object> results, ProcessData data) {
    if (targets.isEmpty()) {
      Ivy.log().warn(Logs.NOTHING_WRITTEN.formatted(element.name(), selection.described()));
      return;
    }
    for (Target target : targets) {
      Object result = results.get(target.decision());
      Object value = target.entry() == null ? result : row(target.decision(), result).get(target.entry());
      data.write(target.expression(), value, target.field());
    }
  }

  private void check(Target target) {
    MappedType type = target.type();
    if (!(type instanceof MappedType.Structure || type instanceof MappedType.ListOf)) {
      return;
    }
    String result = target.entry() == null ? target.decision() : target.entry();
    var fit = StructureFit.of(type, target.field());
    if (!fit.fits()) {
      throw RuleErrors.mapping(Errors.NOT_FITTING.formatted(result, target.decision(), target.expression(),
          String.join("; ", fit.errors()), element.name()));
    }
    if (!fit.warnings().isEmpty()) {
      Warnings.once(Logs.NOT_FILLED.formatted(element.name(), result, target.decision(), target.expression(),
          String.join("; ", fit.warnings())));
    }
  }

  /** @return the entries of the one row a structure result is; none if no rule matched */
  private Map<?, ?> row(String decision, Object value) {
    if (value == null) {
      return Map.of();
    }
    if (value instanceof Map<?, ?> entries) {
      return entries;
    }
    var columns = info.decision(decision).map(DmnModelInfo.Decision::outputs).orElse(List.of()).stream()
        .map(DmnModelInfo.Output::name).toList();
    throw RuleErrors.mapping(Errors.NOT_ONE_ROW.formatted(decision, columns, value, element.name()));
  }
}
