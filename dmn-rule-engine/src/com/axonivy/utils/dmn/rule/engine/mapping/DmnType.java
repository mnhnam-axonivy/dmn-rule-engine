package com.axonivy.utils.dmn.rule.engine.mapping;

import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.kie.dmn.feel.lang.types.BuiltInType;
import org.kie.dmn.feel.util.BuiltInTypeUtils;

import ch.ivyteam.ivy.scripting.objects.Date;
import ch.ivyteam.ivy.scripting.objects.DateTime;
import ch.ivyteam.ivy.scripting.objects.Time;

/** A type of DMN that values of process data are mapped to. Structures and lists are in {@link MappedType}. */
public enum DmnType {

  STRING(BuiltInType.STRING),
  BOOLEAN(BuiltInType.BOOLEAN),
  NUMBER(BuiltInType.NUMBER),
  DATE(BuiltInType.DATE),
  TIME(BuiltInType.TIME),
  DATE_AND_TIME(BuiltInType.DATE_TIME);

  private static final Set<Class<?>> BOOLEANS = Set.of(Boolean.class, boolean.class);
  private static final Set<Class<?>> NUMBERS = Set.of(
      Number.class, Integer.class, Long.class, Short.class, Byte.class, Double.class, Float.class,
      BigDecimal.class, BigInteger.class,
      int.class, long.class, short.class, byte.class, double.class, float.class);
  private static final Set<Class<?>> DATES = Set.of(Date.class, LocalDate.class);
  private static final Set<Class<?>> TIMES = Set.of(Time.class, LocalTime.class);
  private static final Set<Class<?>> DATES_AND_TIMES =
      Set.of(DateTime.class, java.util.Date.class, LocalDateTime.class);

  private final BuiltInType feelType;

  DmnType(BuiltInType feelType) {
    this.feelType = feelType;
  }

  /** @return the name in a .dmn file, e.g. <code>date and time</code> */
  public String dmnName() {
    return feelType.getName();
  }

  public boolean isTemporal() {
    return this == DATE || this == TIME || this == DATE_AND_TIME;
  }

  /** @return empty for every other type, also for none and for Any */
  public static Optional<DmnType> ofDmn(String name) {
    var feelType = BuiltInTypeUtils.determineTypeFromName(name);
    return Stream.of(values()).filter(type -> type.feelType == feelType).findFirst();
  }

  /** @return empty for a data class, a list and a type that is not supported */
  public static Optional<DmnType> ofJava(Type type) {
    if (!(type instanceof Class<?> javaClass)) {
      return Optional.empty();
    }
    if (javaClass == String.class) {
      return Optional.of(STRING);
    }
    if (BOOLEANS.contains(javaClass)) {
      return Optional.of(BOOLEAN);
    }
    if (NUMBERS.contains(javaClass)) {
      return Optional.of(NUMBER);
    }
    if (DATES.contains(javaClass)) {
      return Optional.of(DATE);
    }
    if (TIMES.contains(javaClass)) {
      return Optional.of(TIME);
    }
    if (DATES_AND_TIMES.contains(javaClass)) {
      return Optional.of(DATE_AND_TIME);
    }
    return Optional.empty();
  }
}
