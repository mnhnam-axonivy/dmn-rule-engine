package com.axonivy.utils.rule.engine.engine;

/**
 * The DMN engine the connector uses, found in the application and at the variable <code>RuleEngine.Url</code>.
 *
 * <ul>
 * <li>The application has the project <code>rule-engine-jit</code>: the JIT executor runs in this Axon Ivy Engine.</li>
 * <li>Else the engine at <code>RuleEngine.Url</code>: a JIT executor if it answers <code>/jitdmn/validate</code>,
 * otherwise a decision service built from the .dmn files.</li>
 * </ul>
 *
 * <p>The rules can be edited and activated at runtime with a JIT executor only: every call carries the DMN file of
 * the active version, which the connector keeps. A decision service holds its models, so a change needs a new image
 * of the service.</p>
 */
public enum EngineKind {

  /** The JIT executor of Apache KIE in this Axon Ivy Engine: the project rule-engine-jit is part of the application. */
  INTERNAL_JIT("the internal JIT executor", true),
  /** The JIT executor of Apache KIE in a container, at RuleEngine.Url. */
  EXTERNAL_JIT("the JIT executor at %s", true),
  /** A decision service of Apache KIE, built from the .dmn files, at RuleEngine.Url. */
  EXTERNAL_RUNTIME("the DMN engine at %s", false);

  private final String description;
  private final boolean editable;

  EngineKind(String description, boolean editable) {
    this.description = description;
    this.editable = editable;
  }

  /** @return whether the rules can be edited, stored as versions and activated at runtime */
  public boolean editable() {
    return editable;
  }

  public boolean external() {
    return this != INTERNAL_JIT;
  }

  /** @param url the URL of an external engine; not used for the internal one */
  public String describe(String url) {
    return description.formatted(url);
  }
}
