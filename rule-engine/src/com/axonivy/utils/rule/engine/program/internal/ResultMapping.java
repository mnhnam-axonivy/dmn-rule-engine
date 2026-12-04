package com.axonivy.utils.rule.engine.program.internal;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.axonivy.utils.rule.engine.dmn.DmnModelInfo;
import com.axonivy.utils.rule.engine.mapping.DmnType;
import com.axonivy.utils.rule.engine.mapping.FeelNames;
import com.axonivy.utils.rule.engine.mapping.MappedType;
import com.axonivy.utils.rule.engine.mapping.StructureFit;

import ch.ivyteam.ivy.environment.Ivy;

/**
 * The results of the evaluated decisions, written to the one object the mapping of the element chooses, by name:
 * <ul>
 * <li>the result of a decision fills the field of the object named like the decision;</li>
 * <li>else a structure, e.g. the row of a table with several output columns, fills the fields named like its
 * entries, and the other fields of the object keep their values;</li>
 * <li>else the result of the only decision is the object itself, e.g. a number for <code>in.order.discount</code> or
 * the rows of every matching rule for a list.</li>
 * </ul>
 * <p>A result mapped on its own, in the Rule Mapping panel, fills its field instead. The other columns of its decision
 * fill the fields of the object named like them, if the element chooses an object; else they are not written.</p>
 */
final class ResultMapping {

  private interface Errors {
    String NO_OBJECT = "The results of %s go to %s, which is no field of the process data. Choose a field in the "
        + "section Output of the Business Rule Task '%s', e.g. in.order.";
    String NO_FIELD = "The result '%s' of the decision '%s' goes to %s, which is no field of the process data. Choose a "
        + "field in the Rule Mapping panel of the Business Rule Task '%s', e.g. in.order.discount.";
    String NO_FIELDS = "The object %s has no field for the result(s) %s of %s: each result fills the field with its name. Choose "
        + "another object in the section Output of the Business Rule Task '%s', or add the fields to its data class.";
    String NOT_ONE_ROW = "The decision '%s' has the output columns %s, but its result is not one row of them: %s. The "
        + "Business Rule Task '%s' cannot fill a field per column from it.";
    String NOT_FITTING = "The result '%s' of the decision '%s' does not fit %s: %s. Choose an object that can hold it "
        + "in the section Output of the Business Rule Task '%s'.";
  }

  private interface Logs {
    String NOTHING_WRITTEN = "The Business Rule Task '%s' chooses no object for the results of %s: the decision was "
        + "evaluated, nothing was written. Choose the object in the section Output of its mask.";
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

  /** @return whether the element chooses the object of the results, or maps one of them on its own */
  boolean mapped() {
    return element.mapping(Conf.OUTPUT) != null || selection.decisions(info).stream()
        .anyMatch(decision -> !ownMappings(decision).isEmpty());
  }

  /**
   * Before the evaluation: where each result goes. Every result needs a field; a structure or a list must fit the data
   * class of its field, and a field of that data class the model does not have is a warning, logged once.
   *
   * @return none if the element chooses no object
   */
  List<Target> targets(ProcessData data) {
    var decisions = selection.decisions(info);
    var targets = new ArrayList<Target>();
    String object = element.mapping(Conf.OUTPUT);
    Type objectType = object == null ? null : data.fieldType(object).orElseThrow(() -> RuleErrors.mapping(
        Errors.NO_OBJECT.formatted(selection.described(), object, element.name())));
    var missing = new ArrayList<String>();
    for (var decision : decisions) {
      String name = decision.name();
      Map<String, String> own = ownMappings(decision);
      own.forEach((output, expression) -> targets.add(ownTarget(decision, output, expression, data)));
      if (object == null) {
        continue;
      }
      if (!own.isEmpty()) {
        // the other columns of a row
        decision.outputs().stream().filter(output -> !own.containsKey(output.name()))
            .forEach(output -> field(data, object, output.name()).ifPresentOrElse(
                entryField -> targets.add(new Target(name, output.name(), output.mappedType(),
                    path(object, output.name()), entryField)),
                () -> missing.add(output.name())));
        continue;
      }
      MappedType type = resultType(decision);
      Optional<Type> field = field(data, object, name);
      if (field.isPresent()) {
        targets.add(new Target(name, null, type, path(object, name), field.get()));
      } else if (type instanceof MappedType.Structure structure) {
        structure.components().forEach((entry, entryType) -> field(data, object, entry).ifPresentOrElse(
            entryField -> targets.add(new Target(name, entry, entryType, path(object, entry), entryField)),
            () -> missing.add(entry)));
      } else if (decisions.size() == 1 && holdsItself(objectType)) {
        targets.add(new Target(name, null, type, object, objectType));
      } else {
        missing.add(name);
      }
    }
    if (!missing.isEmpty()) {
      throw RuleErrors.mapping(Errors.NO_FIELDS.formatted(object, missing, selection.described(), element.name()));
    }
    targets.forEach(this::check);
    return targets;
  }

  /** @return the field each result mapped on its own goes to, by the name of its output column */
  private Map<String, String> ownMappings(DmnModelInfo.Decision decision) {
    var own = new LinkedHashMap<String, String>();
    for (var output : decision.outputs()) {
      String expression = element.mapping(selection.outputKey(decision.name(), output.name()));
      if (expression != null) {
        own.put(output.name(), expression);
      }
    }
    return own;
  }

  /** A column of a row goes to its field as an entry; the one result of a decision as the whole result. */
  private Target ownTarget(DmnModelInfo.Decision decision, String output, String expression, ProcessData data) {
    Type field = data.fieldType(expression).orElseThrow(() -> RuleErrors.mapping(
        Errors.NO_FIELD.formatted(output, decision.name(), expression, element.name())));
    MappedType type = decision.outputs().stream().filter(candidate -> candidate.name().equals(output)).findFirst()
        .map(DmnModelInfo.Output::mappedType).orElse(NO_TYPE);
    String entry = decision.outputs().size() > 1 ? output : null;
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

  /** @return a structure for a table with several output columns: its row */
  private static MappedType resultType(DmnModelInfo.Decision decision) {
    var outputs = decision.outputs();
    if (outputs.size() == 1) {
      return outputs.get(0).mappedType();
    }
    if (outputs.isEmpty()) {
      return NO_TYPE;
    }
    var row = new MappedType.Structure(null);
    outputs.forEach(output -> row.addComponent(output.name(), output.mappedType()));
    return row;
  }

  /** @return whether the object can be a result itself: a value or a list, no data class with fields */
  private static boolean holdsItself(Type object) {
    Type raw = object instanceof ParameterizedType parameterized ? parameterized.getRawType() : object;
    return DmnType.ofJava(object).isPresent() || raw instanceof Class<?> type && Collection.class.isAssignableFrom(type);
  }

  private static Optional<Type> field(ProcessData data, String object, String name) {
    return data.fieldType(path(object, name));
  }

  private static String path(String object, String name) {
    return object + "." + FeelNames.toFieldName(name);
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
