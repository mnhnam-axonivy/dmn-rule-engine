package com.axonivy.utils.dmn.rule.engine.mapping;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.axonivy.utils.dmn.rule.engine.mapping.internal.BeanProperties;
import com.axonivy.utils.dmn.rule.engine.utils.FieldPathUtils;
import com.axonivy.utils.dmn.rule.engine.utils.TypeUtils;

/**
 * How the type of a field fits a structure or a list of a model: an error for a component the field cannot hold, a
 * warning for a field of a data class that the model does not have.
 */
public record StructureFit(List<String> errors, List<String> warnings) {

  private interface Texts {
    String NO_FIELD = "the data class %s has no field '%s'";
    String WRONG_TYPE = "%s is a %s, the model needs a %s";
    String NOT_IN_MODEL = "the field '%s' of %s is not in the model";
    String NO_ELEMENT_TYPE = "%s is a list without a type of its elements";
    String THE_FIELD = "the field";
  }

  private static final String ELEMENT = "[]";

  /** @param field the declared type of the field, with its generics */
  public static StructureFit of(MappedType type, Type field) {
    var fit = new StructureFit(new ArrayList<>(), new ArrayList<>());
    fit.compare(type, field, "", new HashSet<>());
    return new StructureFit(List.copyOf(fit.errors), List.copyOf(fit.warnings));
  }

  public boolean fits() {
    return errors.isEmpty();
  }

  private void compare(MappedType type, Type field, String path, Set<List<Object>> visited) {
    switch (type) {
      case MappedType.Structure structure -> structure(structure, field, path, visited);
      case MappedType.ListOf list -> list(list, field, path, visited);
      case MappedType.Value value -> value(value, field, path);
      case MappedType.Any _, MappedType.Unsupported _ -> {
        // the type is not supported: nothing can fit it
      }
    }
  }

  private void structure(MappedType.Structure structure, Type field, String path, Set<List<Object>> visited) {
    Class<?> raw = TypeUtils.rawType(field);
    if (!TypeUtils.isDataClass(raw)) {
      errors.add(Texts.WRONG_TYPE.formatted(subject(path), raw.getSimpleName(), structure.label()));
      return;
    }
    // a structure that contains itself, in a data class that does too
    if (!visited.add(List.of(structure, raw))) {
      return;
    }
    structure.components().forEach((name, component) -> {
      var property = BeanProperties.find(raw, name);
      if (property.isEmpty()) {
        errors.add(Texts.NO_FIELD.formatted(raw.getSimpleName(), FieldPathUtils.join(path, name)));
      } else {
        compare(component, property.get().type(), FieldPathUtils.join(path, name), visited);
      }
    });
    // only fields a model can have: an enum or a duration is never in it
    BeanProperties.of(raw).stream()
        .filter(property -> !structure.components().containsKey(property.name()))
        .filter(property -> ValueConverter.isMapped(property.type()))
        .forEach(property -> warnings.add(
            Texts.NOT_IN_MODEL.formatted(FieldPathUtils.join(path, property.name()), raw.getSimpleName())));
  }

  private void list(MappedType.ListOf list, Type field, String path, Set<List<Object>> visited) {
    Class<?> raw = TypeUtils.rawType(field);
    if (!Collection.class.isAssignableFrom(raw)) {
      errors.add(Texts.WRONG_TYPE.formatted(subject(path), raw.getSimpleName(), list.label()));
    } else if (field instanceof ParameterizedType parameterized) {
      String elementPath = path.isEmpty() ? path : path + ELEMENT;
      compare(list.element(), parameterized.getActualTypeArguments()[0], elementPath, visited);
    } else {
      errors.add(Texts.NO_ELEMENT_TYPE.formatted(subject(path)));
    }
  }

  private void value(MappedType.Value value, Type field, String path) {
    Optional<DmnType> java = DmnType.ofJava(field);
    if (java.isEmpty() || !convertible(java.get(), value.type())) {
      errors.add(Texts.WRONG_TYPE.formatted(subject(path), TypeUtils.rawType(field).getSimpleName(), value.label()));
    }
  }

  /** A date and a date and time are converted to each other. */
  private static boolean convertible(DmnType java, DmnType model) {
    return java == model || java != DmnType.TIME && model != DmnType.TIME && java.isTemporal() && model.isTemporal();
  }

  private static String subject(String path) {
    return path.isEmpty() ? Texts.THE_FIELD : "'" + path + "'";
  }
}
