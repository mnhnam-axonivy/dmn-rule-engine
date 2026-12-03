package com.axonivy.utils.rule.engine;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import com.axonivy.utils.rule.engine.dmn.DmnModelInfo;
import com.axonivy.utils.rule.engine.dmn.ProjectDmnFiles;
import com.axonivy.utils.rule.engine.engine.DecisionService;
import com.axonivy.utils.rule.engine.engine.DmnEngine;
import com.axonivy.utils.rule.engine.engine.EngineKind;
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

/**
 * Java API of the Axon Ivy Rules Engine: evaluate decisions and manage the versions of DMN models.
 * <p>This is the API for a Rules UI. The versions are stored in the file area of the application, see
 * {@link VersionStore}. Decisions are evaluated by the DMN engine of the application, see {@link EngineKind}: the JIT
 * executor of the project rule-engine-jit, or an external engine at the variable <code>RuleEngine.Url</code>. A change
 * is live as soon as the call returns.</p>
 * <p>With a decision service as DMN engine, which holds its models, the rules cannot be changed at runtime: the calls
 * that store, release, activate or withdraw versions fail with NOT_EDITABLE, and {@link #evaluate(String, String, Map)}
 * evaluates the model of the service.</p>
 *
 * <pre><code>
 * // a business user changed a rule in the editor of the Portal
 * ModelVersion draft = RuleEngine.register("discount", dmnXml, "rule.editor", "Gold discount raised");
 * RuleEngine.approve("discount", draft.version());
 * RuleEngine.activate("discount", draft.version(), "rule.approver");
 * // something is wrong: back to the version that was active before
 * RuleEngine.rollback("discount", "rule.approver");
 * </code></pre>
 */
public final class RuleEngine {

  private interface Errors {
    String UNWRITABLE = "Cannot write %s";
  }

  private static volatile DmnEngine engine;
  private static volatile DecisionService decisionService;

  private RuleEngine() {}

  /**
   * @return a client of the DMN engine of the application, with the timeout of the variable
   *         <code>RuleEngine.TimeoutSeconds</code>
   * @throws com.axonivy.utils.rule.engine.engine.exception.RuleEngineUnreachableException if there is no DMN engine:
   *           neither the project rule-engine-jit nor an engine that answers at <code>RuleEngine.Url</code>
   */
  public static RuleEngineClient client() {
    return client(RuleEngineConfig.fromVariables());
  }

  public static RuleEngineClient client(RuleEngineConfig config) {
    if (engine != null) {
      return RuleEngineClient.builder().engine(engine).timeout(config.timeout()).build();
    }
    if (decisionService != null) {
      return RuleEngineClient.builder().decisionService(decisionService).timeout(config.timeout()).build();
    }
    return Engines.client(config);
  }

  /**
   * Replaces the DMN engine of {@link #client()} by a JIT executor, e.g. by a stand-in in tests; null for the DMN
   * engine of the application.
   */
  public static void engine(DmnEngine replacement) {
    engine = replacement;
    decisionService = null;
  }

  /** Replaces the DMN engine of {@link #client()} by a decision service, e.g. by a stand-in in tests. */
  public static void decisionService(DecisionService replacement) {
    decisionService = replacement;
    engine = null;
  }

  /** @return what the DMN engine of the application is */
  public static EngineKind engineKind() {
    return client().kind();
  }

  /** @return whether the rules can be edited, stored as versions and activated at runtime: with a JIT executor */
  public static boolean editable() {
    return client().editable();
  }

  /**
   * @return the name by which a decision service knows the model: the name its .dmn file declares, else the name of
   *         the model
   */
  public static String deployedName(String model) {
    return ProjectDmnFiles.findInApplication(model)
        .map(file -> ProjectDmnFiles.load(file).info())
        .map(DmnModelInfo::name)
        .filter(name -> !name.isBlank())
        .orElse(model);
  }

  /**
   * Evaluates a decision with the active version of a model.
   *
   * @param model name of the model, the name of the .dmn file without extension
   * @param decision name of the decision, or null to evaluate all decisions of the model
   * @param input values by the name of the DMN input
   */
  public static EvaluateResponse evaluate(String model, String decision, Map<String, Object> input) {
    var client = client();
    var request = EvaluateRequest.builder().decision(decision).input(input).build();
    if (!client.editable()) {
      return Evaluator.evaluateDeployed(client, model, deployedName(model), request);
    }
    var store = VersionStore.current();
    return Evaluator.evaluate(client, store, store.active(model), request);
  }

  /**
   * Evaluates a decision with a specific version, active or not, e.g. a draft for a test run before it goes live.
   */
  public static EvaluateResponse evaluate(String model, int version, String decision, Map<String, Object> input) {
    var client = editableClient();
    var store = VersionStore.current();
    return Evaluator.evaluate(client, store, store.version(model, version),
        EvaluateRequest.builder().decision(decision).input(input).build());
  }

  /** @return all versions of a model, newest first */
  public static List<ModelVersion> versions(String model) {
    return VersionStore.current().versions(model);
  }

  /**
   * Stores a changed DMN file as a new draft, e.g. from a Rules UI. It does not go live before it is activated.
   * The DMN engine checks the file first.
   */
  public static ModelVersion register(String model, String dmn, String author, String description) {
    return ModelDeployer.register(editableClient(), VersionStore.current(), model, RegisterVersionRequest.builder()
        .content(dmn)
        .author(author)
        .description(description)
        .source(VersionSource.PORTAL)
        .activate(false)
        .build());
  }

  /** Releases a draft for activation. */
  public static ModelVersion approve(String model, int version) {
    editableClient();
    return VersionStore.current().approve(model, version);
  }

  /** Makes a version live at once. The version that was active is retired. */
  public static ModelVersion activate(String model, int version, String user) {
    editableClient();
    return VersionStore.current().activate(model, version, user, null);
  }

  /** Makes a version live at the effective date. Until then the current version stays active. */
  public static ModelVersion activate(String model, int version, String user, OffsetDateTime effectiveDate) {
    editableClient();
    return VersionStore.current().activate(model, version, user, effectiveDate);
  }

  /** Activates the version that was active before the current one. */
  public static ModelVersion rollback(String model, String user) {
    editableClient();
    return VersionStore.current().rollback(model, user);
  }

  /** Withdraws a version that is not active. */
  public static ModelVersion retire(String model, int version) {
    editableClient();
    return VersionStore.current().retire(model, version);
  }

  /**
   * Stores the .dmn files of a project as versions. This is what happens on a deployment.
   * A version from the project goes live, unless the active version was activated from the Portal.
   *
   * @return the version of every .dmn file of the project
   */
  public static List<ModelVersion> deploy(Project project) {
    return ModelDeployer.deployAll(project, editableClient(), VersionStore.current());
  }

  /**
   * Writes the DMN file of a version back into the dmn folder of a project,
   * so the project holds the rules that are live.
   *
   * @return the written file
   */
  public static Path export(String model, int version, Project project) {
    editableClient();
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

  /** @throws com.axonivy.utils.rule.engine.engine.exception.RuleEngineApiException NOT_EDITABLE with a decision service */
  private static RuleEngineClient editableClient() {
    var client = client();
    client.requireEditable();
    return client;
  }
}
