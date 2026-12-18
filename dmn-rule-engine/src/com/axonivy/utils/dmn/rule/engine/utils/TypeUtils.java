package com.axonivy.utils.dmn.rule.engine.utils;

import java.lang.reflect.Modifier;
import java.lang.reflect.Type;
import java.util.List;

public final class TypeUtils {

  private static final List<String> FRAMEWORK_PACKAGES = List.of("java.", "javax.", "jakarta.", "ch.ivyteam.");

  private TypeUtils() {}

  /** @return e.g. List for List&lt;String&gt;; Object for a type without a class */
  public static Class<?> rawType(Type type) {
    Class<?> raw = type == null ? null : org.apache.commons.lang3.reflect.TypeUtils.getRawType(type, null);
    return raw == null ? Object.class : raw;
  }

  public static boolean isFrameworkClass(Class<?> type) {
    String name = type.getName();
    return FRAMEWORK_PACKAGES.stream().anyMatch(name::startsWith);
  }

  /** @return whether it is a class of a project: no framework class, primitive, enum, array or interface */
  public static boolean isProjectClass(Class<?> type) {
    return type != null && !type.isPrimitive() && !type.isEnum() && !type.isArray() && !type.isInterface()
        && !isFrameworkClass(type);
  }

  public static boolean isDataClass(Class<?> type) {
    return isProjectClass(type) && !Modifier.isAbstract(type.getModifiers());
  }
}
