package com.axonivy.utils.rule.engine.program.internal;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.axonivy.utils.rule.engine.mapping.FeelNames;
import com.axonivy.utils.rule.engine.mapping.FieldLocator;
import com.axonivy.utils.rule.engine.mapping.MappedType;
import com.axonivy.utils.rule.engine.mapping.StructureFit;
import com.axonivy.utils.rule.engine.mapping.ValueConverter;

/**
 * The inputs of a decision, read from the one object the mapping of the element chooses: each input reads the field
 * of the object with its name. A decision with a single input reads the object itself if it has no such field, e.g.
 * <code>in.invoice</code> for the input <code>invoice</code> that New DMN Rule creates from the data class Invoice.
 * <p>An input mapped on its own, in the Rule Mapping panel, reads its process data instead: a field or a
 * calculation.</p>
 */
final class InputMapping {

  private interface Errors {
    String NO_OBJECT = "No object for the input(s) %s of %s. Choose the object they come from in the section Input "
        + "of the Business Rule Task '%s', e.g. in.order, or map them in its Rule Mapping panel.";
    String NO_FIELDS = "The object %s has no field for the input(s) %s of %s: each input reads the field with its name. Choose "
        + "another object in the section Input of the Business Rule Task '%s', or add the fields to its data class.";
    String WRONG_INPUT = "%s of %s has the type %s, but %s gives a value of the type %s. Choose process data of that "
        + "type in the section Input of the Business Rule Task '%s'.";
    String THE_INPUT = "The input '%s'";
    String THE_COMPONENT = "The component '%s' of the input '%s'";
    String UNMAPPABLE = "Cannot map %s to the input '%s' of %s: %s. Check the section Input of the Business Rule "
        + "Task '%s'.";
    String NOT_FITTING = "The input '%s' of %s does not fit %s: %s. Choose an object that can give it in the section "
        + "Input of the Business Rule Task '%s'.";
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

  /** @return whether the element chooses the object of the inputs, or maps one of them on its own */
  boolean mapped(List<String> inputs) {
    return element.mapping(Conf.INPUT) != null
        || inputs.stream().anyMatch(input -> element.mapping(selection.inputKey(input)) != null);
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
    var byName = new ArrayList<String>();
    for (String input : inputs) {
      String own = element.mapping(selection.inputKey(input));
      if (own == null) {
        byName.add(input);
      } else {
        sources.add(new Source(input, types.getOrDefault(input, NO_TYPE), own, data.fieldType(own).orElse(null),
            data.value(own)));
      }
    }
    if (byName.isEmpty()) {
      return sources;
    }
    String object = element.mapping(Conf.INPUT);
    if (object == null) {
      throw RuleErrors.mapping(Errors.NO_OBJECT.formatted(byName, selection.described(), element.name()));
    }
    // read once: it may be a calculation
    Object value = data.value(object);
    Type type = data.fieldType(object).orElse(value == null ? null : value.getClass());
    var missing = new ArrayList<String>();
    for (String input : byName) {
      MappedType inputType = types.getOrDefault(input, NO_TYPE);
      String name = FeelNames.toFieldName(input);
      Optional<Type> field = type == null ? Optional.empty() : FieldLocator.fieldType(type, name);
      if (field.isPresent()) {
        Object fieldValue = value == null ? null : FieldLocator.fieldValue(value, name);
        sources.add(new Source(input, inputType, object + "." + name, field.get(), fieldValue));
      } else if (inputs.size() == 1) {
        sources.add(new Source(input, inputType, object, type, value));
      } else {
        missing.add(input);
      }
    }
    if (!missing.isEmpty()) {
      throw RuleErrors.mapping(Errors.NO_FIELDS.formatted(object, missing, selection.described(), element.name()));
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
