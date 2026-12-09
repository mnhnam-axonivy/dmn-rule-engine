package com.axonivy.utils.rule.engine;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import com.axonivy.utils.rule.engine.dmn.ProjectDmnFiles;
import com.axonivy.utils.rule.engine.engine.DmnEngine;
import com.axonivy.utils.rule.engine.engine.RuleEngineClient;
import com.axonivy.utils.rule.engine.engine.internal.Engines;
import com.axonivy.utils.rule.engine.evaluation.Evaluator;
import com.axonivy.utils.rule.engine.evaluation.entity.EvaluateRequest;
import com.axonivy.utils.rule.engine.evaluation.entity.EvaluateResponse;
import com.axonivy.utils.rule.engine.version.ModelDeployer;
import com.axonivy.utils.rule.engine.version.VersionStore;
import com.axonivy.utils.rule.engine.version.entity.ModelVersion;
import com.axonivy.utils.rule.engine.version.entity.RegisterVersionRequest;
import com.axonivy.utils.rule.engine.version.entity.VersionSource;

import ch.ivyteam.ivy.application.project.Project;

/** Java API of the rule engine: evaluate decisions and manage the versions of DMN models. */
public final class RuleEngine {

  private interface Errors {
    String UNWRITABLE = "Cannot write %s";
  }

  private static volatile DmnEngine engine;

  private RuleEngine() {}

  /**
   * @return the client of the internal JIT executor
   */
  public static RuleEngineClient client() {
    return client(RuleEngineConfig.fromVariables());
  }

  public static RuleEngineClient client(RuleEngineConfig config) {
    if (engine != null) {
      return RuleEngineClient.builder().engine(engine).timeout(config.timeout()).build();
    }
    return Engines.client(config);
  }

  /** Overrides the engine, e.g. in tests; null restores the application's engine. */
  public static void engine(DmnEngine replacement) {
    engine = replacement;
  }

  /**
   * Evaluates the active version.
   * @param model the .dmn file name without extension
   * @param decision null for all decisions
   */
  public static EvaluateResponse evaluate(String model, String decision, Map<String, Object> input) {
    var request = EvaluateRequest.builder().decision(decision).input(input).build();
    var store = VersionStore.current();
    return Evaluator.evaluate(client(), store, store.active(model), request);
  }

  public static EvaluateResponse evaluate(String model, int version, String decision, Map<String, Object> input) {
    var client = client();
    var store = VersionStore.current();
    return Evaluator.evaluate(client, store, store.version(model, version),
        EvaluateRequest.builder().decision(decision).input(input).build());
  }

  /** @return newest first */
  public static List<ModelVersion> versions(String model) {
    return VersionStore.current().versions(model);
  }

  /** Stores a new draft after the engine checked it. */
  public static ModelVersion register(String model, String dmn, String author, String description) {
    return ModelDeployer.register(client(), VersionStore.current(), model, RegisterVersionRequest.builder()
        .content(dmn)
        .author(author)
        .description(description)
        .source(VersionSource.PORTAL)
        .activate(false)
        .build());
  }

  public static ModelVersion approve(String model, int version) {
    return VersionStore.current().approve(model, version);
  }

  public static ModelVersion activate(String model, int version, String user) {
    return VersionStore.current().activate(model, version, user, null);
  }

  public static ModelVersion activate(String model, int version, String user, OffsetDateTime effectiveDate) {
    return VersionStore.current().activate(model, version, user, effectiveDate);
  }

  public static ModelVersion rollback(String model, String user) {
    return VersionStore.current().rollback(model, user);
  }

  public static ModelVersion retire(String model, int version) {
    return VersionStore.current().retire(model, version);
  }

  /** Stores the project's .dmn files as versions; they go live unless a rule owner's version is active. */
  public static List<ModelVersion> deploy(Project project) {
    return ModelDeployer.deployAll(project, client(), VersionStore.current());
  }

  /** Writes a version back into the project's dmn folder. */
  public static Path export(String model, int version, Project project) {
    String dmn = VersionStore.current().content(model, version);
    Path file = ProjectDmnFiles.find(project, model)
        .map(ProjectDmnFiles.DmnFile::path)
        .orElseGet(() -> project.directory().resolve(ProjectDmnFiles.DMN_FOLDER)
            .resolve(model + ProjectDmnFiles.DMN_EXTENSION));
    try {
      Files.createDirectories(file.getParent());
      Files.writeString(file, dmn, StandardCharsets.UTF_8);
    } catch (IOException ex) {
      throw new IllegalStateException(Errors.UNWRITABLE.formatted(file), ex);
    }
    ProjectDmnFiles.refresh();
    return file;
  }
}
