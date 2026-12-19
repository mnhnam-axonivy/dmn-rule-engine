package com.axonivy.utils.dmn.rule.engine.mapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import com.axonivy.utils.dmn.rule.engine.test.Customer;
import com.axonivy.utils.dmn.rule.engine.test.Segment;
import com.axonivy.utils.dmn.rule.engine.test.TestData;

import ch.ivyteam.ivy.scripting.objects.Date;
import ch.ivyteam.ivy.scripting.objects.DateTime;
import ch.ivyteam.ivy.scripting.objects.Duration;
import ch.ivyteam.ivy.scripting.objects.Time;

class TestDmnType {

  @ParameterizedTest
  @MethodSource("javaTypes")
  void ofJava(Type type, DmnType dmnType) {
    assertThat(DmnType.ofJava(type)).isEqualTo(Optional.ofNullable(dmnType));
  }

  @ParameterizedTest
  @EnumSource
  void ofDmn_findsEachTypeByItsName(DmnType type) {
    assertThat(DmnType.ofDmn(type.dmnName())).contains(type);
  }

  @ParameterizedTest
  @CsvSource(textBlock = """
      dateTime,               DATE_AND_TIME
      structure,
      list of number,
      Any,
      days and time duration,
      ,
      """)
  void ofDmn_otherNames(String name, DmnType type) {
    assertThat(DmnType.ofDmn(name)).isEqualTo(Optional.ofNullable(type));
  }

  @SuppressWarnings("unused")
  static Stream<Arguments> javaTypes() throws NoSuchMethodException {
    return Stream.of(
        arguments(String.class, DmnType.STRING),
        arguments(Boolean.class, DmnType.BOOLEAN),
        arguments(boolean.class, DmnType.BOOLEAN),
        arguments(Number.class, DmnType.NUMBER),
        arguments(Integer.class, DmnType.NUMBER),
        arguments(double.class, DmnType.NUMBER),
        arguments(BigDecimal.class, DmnType.NUMBER),
        arguments(Date.class, DmnType.DATE),
        arguments(LocalDate.class, DmnType.DATE),
        arguments(Time.class, DmnType.TIME),
        arguments(LocalTime.class, DmnType.TIME),
        arguments(DateTime.class, DmnType.DATE_AND_TIME),
        arguments(java.util.Date.class, DmnType.DATE_AND_TIME),
        arguments(LocalDateTime.class, DmnType.DATE_AND_TIME),
        arguments(Duration.class, null),
        arguments(Segment.class, null),
        arguments(Customer.class, null),
        arguments(TestData.class.getMethod("getLabels").getGenericReturnType(), null),
        arguments(Object.class, null));
  }
}
