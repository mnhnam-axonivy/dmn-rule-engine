package com.axonivy.utils.dmn.rule.engine.mapping;

import java.lang.reflect.Array;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.temporal.Temporal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.axonivy.utils.dmn.rule.engine.mapping.internal.BeanProperties;
import com.axonivy.utils.dmn.rule.engine.mapping.internal.Temporals;
import com.axonivy.utils.dmn.rule.engine.utils.FieldPathUtils;
import com.axonivy.utils.dmn.rule.engine.utils.TypeUtils;

/**
 * Between process data and the JSON values of the DMN engine. An input follows the type the model declares: a data
 * class gives the components of its structure and nothing else. A result follows the type of its field: a structure
 * becomes a new object of the data class of the field.
 */
public final class ValueConverter {

  private interface Errors {
    String UNSUPPORTED_FIELD = "the field%s has the type %s. Supported are String, Boolean, Number (Integer, Long, "
        + "Double, BigDecimal and the like), Date, Time, DateTime, java.util.Date, LocalDate, LocalTime, "
        + "LocalDateTime, data classes and lists.";
    String UNSUPPORTED_TYPE = "the model declares the type %s, which is not supported%s";
    String MISMATCH = "The value '%s' (%s) cannot be converted to %s%s";
    String NO_FIELD = "the data class %s has no field '%s'%s";
    String NOT_CREATED = "Cannot create an object of the data class %s: %s";
    String WRONG_TYPE = "the model declares a %s%s, but the value has the type %s";
  }

  /** A value of the process data that does not fit the type the model declares for it. */
  public static final class WrongType extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    private final String path;
    private final String declared;
    private final String actual;

    private WrongType(String path, String declared, Object value) {
      super(Errors.WRONG_TYPE.formatted(declared, FieldPathUtils.at(path), value.getClass().getSimpleName()));
      this.path = path;
      this.declared = declared;
      this.actual = value.getClass().getSimpleName();
    }

    /** @return e.g. <code>positions[0].city</code>; empty for the value itself */
    public String path() {
      return path;
    }

    /** @return e.g. <code>date</code> */
    public String declared() {
      return declared;
    }

    /** @return e.g. <code>String</code> */
    public String actual() {
      return actual;
    }
  }

  private ValueConverter() {}

  /**
   * @param type the type the model declares for the value
   * @return a String, a Number, a Boolean, an ISO text for a date or a time, a Map for a structure, a List, or null
   * @throws WrongType if the value, or a part of it, does not fit the type
   */
  public static Object toJson(Object value, MappedType type) {
    return toJson(value, type, "");
  }

  private static Object toJson(Object value, MappedType type, String path) {
    if (value == null) {
      return null;
    }
    return switch (type) {
      case MappedType.Value simple -> valueToJson(value, simple.type(), path);
      case MappedType.Structure structure -> structureToJson(value, structure, path);
      case MappedType.ListOf list -> listToJson(value, list, path);
      case MappedType.Any _, MappedType.Unsupported _ -> throw new IllegalArgumentException(
          Errors.UNSUPPORTED_TYPE.formatted(type.label(), FieldPathUtils.at(path)));
    };
  }

  private static Object valueToJson(Object value, DmnType type, String path) {
    if (type.isTemporal()) {
      return Temporals.of(value).flatMap(temporal -> Temporals.toJson(temporal, type))
          .orElseThrow(() -> new WrongType(path, type.dmnName(), value));
    }
    if (DmnType.ofJava(value.getClass()).orElse(null) != type) {
      throw new WrongType(path, type.dmnName(), value);
    }
    return value;
  }

  private static Map<String, Object> structureToJson(Object value, MappedType.Structure structure, String path) {
    if (!(value instanceof Map<?, ?>) && !TypeUtils.isDataClass(value.getClass())) {
      throw new WrongType(path, structure.label(), value);
    }
    var json = new LinkedHashMap<String, Object>();
    structure.components().forEach((name, type) -> {
      String componentPath = FieldPathUtils.join(path, name);
      json.put(name, toJson(component(value, name, componentPath), type, componentPath));
    });
    return json;
  }

  private static Object component(Object value, String name, String path) {
    if (value instanceof Map<?, ?> map) {
      return map.get(name);
    }
    return BeanProperties.find(value.getClass(), name)
        .orElseThrow(() -> new IllegalArgumentException(
            Errors.NO_FIELD.formatted(value.getClass().getSimpleName(), name, FieldPathUtils.at(path))))
        .read(value);
  }

  private static List<Object> listToJson(Object value, MappedType.ListOf list, String path) {
    List<Object> items = items(value).orElseThrow(() -> new WrongType(path, list.label(), value));
    var json = new ArrayList<Object>();
    for (int index = 0; index < items.size(); index++) {
      json.add(toJson(items.get(index), list.element(), FieldPathUtils.element(path, index)));
    }
    return json;
  }

  private static Optional<List<Object>> items(Object value) {
    if (value instanceof Collection<?> collection) {
      return Optional.of(new ArrayList<>(collection));
    }
    if (value.getClass().isArray()) {
      var items = new ArrayList<Object>();
      for (int index = 0; index < Array.getLength(value); index++) {
        items.add(Array.get(value, index));
      }
      return Optional.of(items);
    }
    return Optional.empty();
  }

  /**
   * @param target the type of the field that takes the value
   * @return null for no value
   * @throws IllegalArgumentException if the type of the field is not supported, or the value does not fit it
   */
  public static Object fromJson(Object json, Type target) {
    return fromJson(json, target, "");
  }

  private static Object fromJson(Object json, Type target, String path) {
    Class<?> raw = TypeUtils.rawType(target);
    if (Collection.class.isAssignableFrom(raw)) {
      return listFromJson(json, target, raw, path);
    }
    var type = DmnType.ofJava(target);
    if (type.isPresent()) {
      return valueFromJson(json, type.get(), raw, path);
    }
    if (TypeUtils.isDataClass(raw)) {
      return dataClassFromJson(json, raw, path);
    }
    throw unsupportedField(target, path);
  }

  private static Object valueFromJson(Object json, DmnType type, Class<?> target, String path) {
    if (json == null) {
      return null;
    }
    if (type.isTemporal()) {
      Optional<Temporal> temporal = json instanceof String text ? Temporals.parse(text) : Temporals.of(json);
      return temporal.flatMap(value -> Temporals.toField(value, target))
          .orElseThrow(() -> mismatch(json, target, path, null));
    }
    if (DmnType.ofJava(json.getClass()).orElse(null) != type) {
      throw mismatch(json, target, path, null);
    }
    try {
      return type == DmnType.NUMBER ? toNumber((Number) json, target) : json;
    } catch (ArithmeticException ex) {
      throw mismatch(json, target, path, ex);
    }
  }

  /** A field of the List of Ivy gets one, any other a java.util.List. */
  private static Object listFromJson(Object json, Type target, Class<?> raw, String path) {
    Type element = target instanceof ParameterizedType parameterized
        ? parameterized.getActualTypeArguments()[0]
        : Object.class;
    boolean ivyList = raw == ch.ivyteam.ivy.scripting.objects.List.class;
    if (!ivyList && !raw.isAssignableFrom(ArrayList.class) || !isMapped(element)) {
      throw unsupportedField(target, path);
    }
    if (json == null) {
      return null;
    }
    if (!(json instanceof List<?> items)) {
      throw mismatch(json, target, path, null);
    }
    var values = new ArrayList<Object>();
    for (int index = 0; index < items.size(); index++) {
      values.add(fromJson(items.get(index), element, FieldPathUtils.element(path, index)));
    }
    return ivyList ? ivyList(TypeUtils.rawType(element), values) : values;
  }

  @SuppressWarnings("unchecked")
  private static Object ivyList(Class<?> element, List<Object> values) {
    return ch.ivyteam.ivy.scripting.objects.List.create((Class<Object>) element, values);
  }

  private static Object dataClassFromJson(Object json, Class<?> dataClass, String path) {
    if (json == null) {
      return null;
    }
    if (!(json instanceof Map<?, ?> entries)) {
      throw mismatch(json, dataClass, path, null);
    }
    Object object = newObject(dataClass);
    for (var entry : entries.entrySet()) {
      String name = String.valueOf(entry.getKey());
      String componentPath = FieldPathUtils.join(path, name);
      var property = BeanProperties.find(dataClass, name).orElseThrow(() -> new IllegalArgumentException(
          Errors.NO_FIELD.formatted(dataClass.getSimpleName(), name, FieldPathUtils.at(componentPath))));
      property.write(object, fromJson(entry.getValue(), property.type(), componentPath));
    }
    return object;
  }

  private static Object newObject(Class<?> dataClass) {
    try {
      return dataClass.getDeclaredConstructor().newInstance();
    } catch (ReflectiveOperationException ex) {
      throw new IllegalArgumentException(Errors.NOT_CREATED.formatted(dataClass.getSimpleName(), ex.getMessage()), ex);
    }
  }

  /** @return whether a field of the type can take a result: a value, a data class or a list of them */
  public static boolean isMapped(Type type) {
    Class<?> raw = TypeUtils.rawType(type);
    if (Collection.class.isAssignableFrom(raw)) {
      return type instanceof ParameterizedType parameterized && isMapped(parameterized.getActualTypeArguments()[0]);
    }
    return DmnType.ofJava(type).isPresent() || TypeUtils.isDataClass(raw);
  }

  /** @throws ArithmeticException if the number has decimals or is too large for a whole number type */
  private static Object toNumber(Number json, Class<?> type) {
    BigDecimal number = json instanceof BigDecimal decimal ? decimal : new BigDecimal(json.toString());
    if (type == Integer.class || type == int.class) {
      return number.intValueExact();
    }
    if (type == Long.class || type == long.class) {
      return number.longValueExact();
    }
    if (type == Double.class || type == double.class) {
      return number.doubleValue();
    }
    if (type == Float.class || type == float.class) {
      return number.floatValue();
    }
    if (type == Short.class || type == short.class) {
      return number.shortValueExact();
    }
    if (type == Byte.class || type == byte.class) {
      return number.byteValueExact();
    }
    if (type == BigInteger.class) {
      return number.toBigIntegerExact();
    }
    if (type == BigDecimal.class) {
      return number;
    }
    return wholeOrDecimal(number);
  }

  /** For an Ivy field of the type Number: a whole number stays whole. */
  private static Number wholeOrDecimal(BigDecimal number) {
    if (number.stripTrailingZeros().scale() > 0) {
      return number.doubleValue();
    }
    try {
      return number.intValueExact();
    } catch (ArithmeticException tooLarge) {
      try {
        return number.longValueExact();
      } catch (ArithmeticException evenLarger) {
        return number;
      }
    }
  }

  private static String simpleName(Type type) {
    return type instanceof Class<?> raw ? raw.getSimpleName() : type.getTypeName();
  }

  private static IllegalArgumentException unsupportedField(Type type, String path) {
    return new IllegalArgumentException(
        Errors.UNSUPPORTED_FIELD.formatted(path.isEmpty() ? "" : " '" + path + "'", simpleName(type)));
  }

  private static IllegalArgumentException mismatch(Object json, Type type, String path, Exception cause) {
    var message = Errors.MISMATCH.formatted(json, json.getClass().getSimpleName(), simpleName(type),
        FieldPathUtils.at(path));
    return new IllegalArgumentException(message, cause);
  }
}
