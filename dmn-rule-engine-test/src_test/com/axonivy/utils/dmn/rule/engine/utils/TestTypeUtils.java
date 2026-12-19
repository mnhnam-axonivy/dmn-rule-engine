package com.axonivy.utils.dmn.rule.engine.utils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import java.lang.reflect.Type;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.axonivy.utils.dmn.rule.engine.test.Customer;
import com.axonivy.utils.dmn.rule.engine.test.Segment;
import com.axonivy.utils.dmn.rule.engine.test.TestData;

import ch.ivyteam.ivy.scripting.objects.CompositeObject;
import ch.ivyteam.ivy.scripting.objects.Date;

class TestTypeUtils {

  @ParameterizedTest
  @MethodSource("types")
  void rawType(Type type, Class<?> raw) {
    assertThat(TypeUtils.rawType(type)).isEqualTo(raw);
  }

  @ParameterizedTest
  @MethodSource("classes")
  void isDataClass(Class<?> type, boolean dataClass) {
    assertThat(TypeUtils.isDataClass(type)).isEqualTo(dataClass);
  }

  @SuppressWarnings("unused")
  static Stream<Arguments> types() throws NoSuchMethodException {
    return Stream.of(
        argumentSet("a class", String.class, String.class),
        argumentSet("a generic type", TestData.class.getMethod("getLabels").getGenericReturnType(),
            ch.ivyteam.ivy.scripting.objects.List.class),
        argumentSet("a type variable", List.class.getTypeParameters()[0], Object.class),
        argumentSet("no type", null, Object.class));
  }

  @SuppressWarnings("unused")
  static Stream<Arguments> classes() {
    return Stream.of(
        argumentSet("a data class", Customer.class, true),
        argumentSet("an abstract data class", Shape.class, false),
        argumentSet("a class of the project", TestTypeUtils.class, false),
        argumentSet("an enum", Segment.class, false),
        argumentSet("a class of Java", String.class, false),
        argumentSet("a class of Axon Ivy", Date.class, false));
  }

  private abstract static class Shape extends CompositeObject {

    private static final long serialVersionUID = 1L;
  }
}
