package com.axonivy.utils.rule.engine.program.internal;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.axonivy.utils.rule.engine.mapping.MappedType;
import com.axonivy.utils.rule.engine.mapping.StructureFit;
import com.axonivy.utils.rule.engine.mapping.ValueConverter;

/**
 * The inputs of a decision, each read from the process data its mapping names, in the Rule Mapping view of the VS Code
 * extension: a field, e.g. <code>in.invoice</code>, or a calculation, e.g. <code>in.amount + 1</code>.
 */
final class InputMapping {

  private interface Errors {
    String NOT_MAPPED = "The input(s) %s of %s have no mapping. Map each input to process data in the Rule Mapping "
        + "view of the Business Rule Task '%s', e.g. in.order.";
    String WRONG_INPUT = "%s of %s has the type %s, but %s gives a value of the type %s. Map process data of that "
        + "type in the Rule Mapping view of the Business Rule Task '%s'.";
    String THE_INPUT = "The input '%s'";
    String THE_COMPONENT = "The component '%s' of the input '%s'";
    String UNMAPPABLE = "Cannot map %s to the input '%s' of %s: %s. Check the Rule Mapping view of the Business Rule "
        + "Task '%s'.";
    String NOT_FITTING = "The input '%s' of %s does not fit %s: %s. Map process data that can give it in the Rule "
        + "Mapping view of the Business Rule Task '%s'.";
  }

  private interface Logs {
    String NOT_READ = "The Business Rule Task '%s' gives %s to the input '%s', but the rules do not read all of it: %s.";
  }

  /** The type of an input that the model does not declare. */
  private static final MappedType NO_TYPE = new MappedType.Other(null);

  /**
   * Where an input comes from.
   *
   * @param declared the declared type of the field, or the class of a calculated value; null if unknown
   */
  private record Source(String input, MappedType type, String expression, Type declared, Object value) {}

  private final RuleTaskElement element;
  private final RuleSelection selection;

  InputMapping(RuleTaskElement element, RuleSelection selection) {
    this.element = element;
    this.selection = selection;
  }

  /**
   * After reading the values, the declared type of each field read as a structure or a list must fit it, also while
   * the field is null. A field of its data class that the model does not have is a warning, logged once.
   *
   * @param types the type the model declares for each input, by its name
   * @return the value of every input, as its type says
   */
  Map<String, Object> read(List<String> inputs, Map<String, MappedType> types, ProcessData data) {
    List<Source> sources = sources(inputs, types, data);
    var values = new LinkedHashMap<String, Object>();
    sources.forEach(source -> values.put(source.input(), json(source)));
    sources.forEach(this::check);
    return values;
  }

  private List<Source> sources(List<String> inputs, Map<String, MappedType> types, ProcessData data) {
    var sources = new ArrayList<Source>();
    var unmapped = new ArrayList<String>();
    for (String input : inputs) {
      String expression = element.mapping(selection.inputKey(input));
      if (expression == null) {
        unmapped.add(input);
      } else {
        Object value = data.value(expression);
        Type declared = data.fieldType(expression).orElse(value == null ? null : value.getClass());
        sources.add(new Source(input, types.getOrDefault(input, NO_TYPE), expression, declared, value));
      }
    }
    if (!unmapped.isEmpty()) {
      throw RuleErrors.mapping(Errors.NOT_MAPPED.formatted(unmapped, selection.described(), element.name()));
    }
    return sources;
  }

  /**
   * The model declares a type for the input, the process data has another one: a text for a number, for example, or a
   * text for the date of a component of a data class.
   */
  private Object json(Source source) {
    String input = source.input();
    try {
      return ValueConverter.toJson(source.value(), source.type());
    } catch (ValueConverter.WrongType ex) {
      boolean whole = ex.path().isEmpty();
      String subject = whole ? Errors.THE_INPUT.formatted(input) : Errors.THE_COMPONENT.formatted(ex.path(), input);
      String from = whole ? source.expression()
          : source.expression() + (ex.path().startsWith("[") ? "" : ".") + ex.path();
      throw RuleErrors.mapping(Errors.WRONG_INPUT.formatted(subject, selection.described(), ex.declared(), from,
          ex.actual(), element.name()), ex);
    } catch (IllegalArgumentException ex) {
      throw RuleErrors.mapping(Errors.UNMAPPABLE.formatted(source.expression(), input, selection.described(),
          ex.getMessage(), element.name()), ex);
    }
  }

  private void check(Source source) {
    MappedType type = source.type();
    if (source.declared() == null || !(type instanceof MappedType.Structure || type instanceof MappedType.ListOf)) {
      return;
    }
    var fit = StructureFit.of(type, source.declared());
    if (!fit.fits()) {
      throw RuleErrors.mapping(Errors.NOT_FITTING.formatted(source.input(), selection.described(), source.expression(),
          String.join("; ", fit.errors()), element.name()));
    }
    if (!fit.warnings().isEmpty()) {
      Warnings.once(Logs.NOT_READ.formatted(element.name(), source.expression(), source.input(),
          String.join("; ", fit.warnings())));
    }
  }
}
