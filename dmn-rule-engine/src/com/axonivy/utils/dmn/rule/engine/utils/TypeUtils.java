package com.axonivy.utils.dmn.rule.engine.utils;

import java.lang.reflect.Modifier;
import java.lang.reflect.Type;

import ch.ivyteam.ivy.scripting.objects.CompositeObject;

public final class TypeUtils {

  private TypeUtils() {}

  /** @return e.g. List for List&lt;String&gt;; Object for a type without a class */
  public static Class<?> rawType(Type type) {
    Class<?> raw = type == null ? null : org.apache.commons.lang3.reflect.TypeUtils.getRawType(type, null);
    return raw == null ? Object.class : raw;
  }

  /** @return whether it is a data class of Axon Ivy: every one extends CompositeObject */
  public static boolean isDataClass(Class<?> type) {
    return CompositeObject.class.isAssignableFrom(type) && !Modifier.isAbstract(type.getModifiers());
  }
}
