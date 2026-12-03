package com.axonivy.utils.rule.engine.engine.internal;

import java.util.Optional;

import com.axonivy.utils.rule.engine.engine.DmnEngine;
import com.axonivy.utils.rule.engine.engine.exception.RuleEngineUnreachableException;

import ch.ivyteam.ivy.application.app.Application;
import ch.ivyteam.ivy.application.project.MavenCoordinates;
import ch.ivyteam.ivy.application.project.Project;
import ch.ivyteam.ivy.process.call.SubProcessCallStartEvent;
import ch.ivyteam.ivy.process.call.SubProcessSearchFilter;
import ch.ivyteam.ivy.process.call.SubProcessSearchFilter.SearchScope;

/**
 * The project rule-engine-jit of the application, with the DMN engine of the Kogito JIT executor and its jars. This
 * project cannot see its classes, since rule-engine-jit requires this project: it asks the callable sub process
 * <code>RuleEngineJit/ruleEngineJit()</code> of rule-engine-jit for the engine, and keeps it until the project
 * changes.
 */
public final class JitProject {

  /** The Maven artifact id and the name of the project. */
  public static final String NAME = "rule-engine-jit";
  /** The callable sub process of rule-engine-jit that answers its engine. */
  public static final String SIGNATURE = "ruleEngineJit()";
  private static final String RESULT = "engine";

  private interface Errors {
    String NOT_STARTED = "The project " + NAME + " of the application is not started yet: its callable sub process "
        + SIGNATURE + " is not there.";
    String NO_ENGINE = "The callable sub process " + SIGNATURE + " of " + NAME + " answered %s, not a DMN engine of this "
        + "connector. The projects rule-engine and " + NAME + " of the application need the same version.";
  }

  /** The engine of the project as it was when it answered: a changed project has a new class loader. */
  private record Found(String project, DmnEngine engine) {}

  private static volatile Found found;

  private JitProject() {}

  /**
   * @return the DMN engine of the project rule-engine-jit; empty if the application does not have the project
   * @throws RuleEngineUnreachableException if the project is not started yet, e.g. while the application starts
   * @throws IllegalStateException if the project does not answer an engine of this connector
   */
  public static Optional<DmnEngine> engine() {
    Optional<Project> project = project();
    if (project.isEmpty()) {
      return Optional.empty();
    }
    String key = project.get().id() + "@" + project.get().getLastChangeDate().getTime();
    Found known = found;
    if (known != null && known.project().equals(key)) {
      return Optional.of(known.engine());
    }
    // not kept while the project is not started: the next call asks again
    SubProcessCallStartEvent start = start().orElseThrow(() -> new RuleEngineUnreachableException(Errors.NOT_STARTED, null));
    DmnEngine engine = ask(start);
    found = new Found(key, engine);
    return Optional.of(engine);
  }

  /** @return whether the application has the project rule-engine-jit */
  public static boolean present() {
    return project().isPresent();
  }

  /** Forgets the engine, so the next call asks the project again. */
  public static void forget() {
    found = null;
  }

  private static Optional<Project> project() {
    try {
      return Application.current().projects().all().filter(JitProject::isJitProject).findFirst();
    } catch (RuntimeException ex) {
      return Optional.empty(); // no application, e.g. outside of a request: no internal engine
    }
  }

  /** By its Maven coordinates <code>groupId:artifactId</code>, or by its name. */
  private static boolean isJitProject(Project project) {
    MavenCoordinates coordinates = project.mavenCoordinates();
    String id = coordinates == null ? null : coordinates.id();
    return NAME.equals(project.name()) || (id != null && (id.equals(NAME) || id.endsWith(":" + NAME)));
  }

  private static Optional<SubProcessCallStartEvent> start() {
    return SubProcessCallStartEvent.find(SubProcessSearchFilter.create()
        .setSignature(SIGNATURE)
        .setSearchScope(SearchScope.APPLICATION)
        .toFilter()).stream().findFirst();
  }

  private static DmnEngine ask(SubProcessCallStartEvent start) {
    Object engine = start.call().get(RESULT);
    if (engine instanceof DmnEngine dmnEngine) {
      return dmnEngine;
    }
    throw new IllegalStateException(Errors.NO_ENGINE.formatted(engine == null ? "nothing" : engine.getClass().getName()));
  }
}
