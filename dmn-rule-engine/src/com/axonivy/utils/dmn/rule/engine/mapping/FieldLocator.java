package com.axonivy.utils.dmn.rule.engine.mapping;

import java.lang.reflect.Type;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.axonivy.utils.dmn.rule.engine.mapping.internal.BeanProperties;
import com.axonivy.utils.dmn.rule.engine.utils.TypeUtils;

/** The fields of the process data, by an expression such as <code>in.order.amount</code> or by name. */
public final class FieldLocator {

  private static final int MAX_DEPTH = 4;

  /** @param expression e.g. <code>in.member.purchaseAmount</code> */
  public record Field(String expression, Type type) {}

  private record Node(Class<?> type, String expression, int depth, List<Class<?>> parents) {}

  private FieldLocator() {}

  /**
   * Level by level: a field of the process data wins over a field of a nested data class. An exact name wins over a
   * name that differs only in case, blanks or separators: <code>Risk Level</code> finds <code>riskLevel</code>.
   *
   * @param rootExpression the variable of the process data, e.g. <code>in</code>
   * @param name of a DMN input or result
   */
  public static Optional<Field> findByName(Class<?> root, String rootExpression, String name) {
    String fieldName = FeelNames.toFieldName(name);
    return search(root, rootExpression, fieldName, false)
        .or(() -> search(root, rootExpression, fieldName, true));
  }

  private static Optional<Field> search(Class<?> root, String rootExpression, String name, boolean tolerant) {
    String wanted = tolerant ? normalize(name) : name;
    var queue = new ArrayDeque<Node>();
    queue.add(new Node(root, rootExpression, 0, List.of()));
    while (!queue.isEmpty()) {
      Node node = queue.poll();
      var properties = BeanProperties.of(node.type());
      for (var property : properties) {
        String candidate = tolerant ? normalize(property.name()) : property.name();
        if (candidate.equals(wanted)) {
          return Optional.of(new Field(node.expression() + "." + property.name(), property.type()));
        }
      }
      if (node.depth() >= MAX_DEPTH) {
        continue;
      }
      for (var property : properties) {
        Class<?> nested = TypeUtils.rawType(property.type());
        if (TypeUtils.isProjectClass(nested) && !node.parents().contains(nested) && nested != node.type()) {
          var parents = new ArrayList<>(node.parents());
          parents.add(node.type());
          queue.add(new Node(nested, node.expression() + "." + property.name(), node.depth() + 1, parents));
        }
      }
    }
    return Optional.empty();
  }

  /**
   * @param expression starts with the variable of the process data, e.g. <code>in.member.type</code>
   * @return empty if the expression does not lead to a field
   */
  public static Optional<Type> typeOf(Class<?> root, String expression) {
    String[] segments = expression.trim().split("\\.");
    Type type = root;
    for (int index = 1; index < segments.length; index++) {
      var property = BeanProperties.find(TypeUtils.rawType(type), segments[index].trim());
      if (property.isEmpty()) {
        return Optional.empty();
      }
      type = property.get().type();
    }
    return Optional.of(type);
  }

  /**
   * A nested object that is not set gives null: reading creates nothing in the process data.
   *
   * @param expression starts with the variable of the process data, e.g. <code>in.member.type</code>
   * @return the value, which may be null; empty if the expression does not lead to a field
   */
  public static Optional<Optional<Object>> read(Object data, String expression) {
    String[] segments = expression.trim().split("\\.");
    Object current = data;
    for (int index = 1; index < segments.length; index++) {
      if (current == null) {
        return Optional.of(Optional.empty());
      }
      var property = BeanProperties.find(current.getClass(), segments[index].trim());
      if (property.isEmpty()) {
        return Optional.empty();
      }
      current = property.get().read(current);
    }
    return Optional.of(Optional.ofNullable(current));
  }

  private static String normalize(String name) {
    var normalized = new StringBuilder();
    for (char character : name.toCharArray()) {
      if (Character.isLetterOrDigit(character)) {
        normalized.append(Character.toLowerCase(character));
      }
    }
    return normalized.toString();
  }
}
