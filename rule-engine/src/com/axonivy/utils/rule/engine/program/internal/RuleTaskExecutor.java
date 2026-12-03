package com.axonivy.utils.rule.engine.program.internal;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.apache.commons.lang3.StringUtils;

import com.axonivy.utils.rule.engine.RuleEngine;
import com.axonivy.utils.rule.engine.RuleEngineConfig;
import com.axonivy.utils.rule.engine.dmn.DmnModelInfo;
import com.axonivy.utils.rule.engine.dmn.ProjectDmnFiles;
import com.axonivy.utils.rule.engine.dmn.ProjectDmnFiles.LoadedDmn;
import com.axonivy.utils.rule.engine.dmn.UnsupportedTypes;
import com.axonivy.utils.rule.engine.engine.RuleEngineClient;
import com.axonivy.utils.rule.engine.engine.exception.RuleEngineApiException;
import com.axonivy.utils.rule.engine.engine.exception.RuleEngineException;
import com.axonivy.utils.rule.engine.evaluation.Evaluator;
import com.axonivy.utils.rule.engine.evaluation.entity.EvaluateRequest;
import com.axonivy.utils.rule.engine.evaluation.entity.EvaluateResponse;
import com.axonivy.utils.rule.engine.version.ModelDeployer;
import com.axonivy.utils.rule.engine.version.VersionStore;
import com.axonivy.utils.rule.engine.version.entity.ModelVersion;

import ch.ivyteam.ivy.application.project.Project;
import ch.ivyteam.ivy.bpm.error.BpmError;
import ch.ivyteam.ivy.environment.Ivy;
import ch.ivyteam.ivy.process.program.exec.ProgramContext;

/**
 * Runs a Business Rule Task: maps process data to the inputs of the decision, lets the DMN engine evaluate the
 * model and writes the results back to the process data. Inputs and results go where the
 * mapping of the element says: every input needs process data, a result without a field is not written. An element
 * that maps nothing of its decision, e.g. one saved before its mask had a mapping, finds the fields by name as before
 * (see {@link NameMapping}).
 * <p>A JIT executor evaluates the active version of the model. The versions are stored in the file area of the
 * application; a changed .dmn file of the project is stored as a new version first. A decision service evaluates the
 * model it holds, as the .dmn file of the project describes it; the case remembers {@value #DEPLOYED} as its
 * version.</p>
 * <p>Inputs and results are texts, numbers, truth values, dates and times, data classes and lists, see
 * {@link com.axonivy.utils.rule.engine.mapping.DmnType}. A decision with another type, e.g. a duration, is not
 * evaluated, and process data of another type than its input is not mapped: both are a mapping error.</p>
 */
public class RuleTaskExecutor {

  /** Prefix of the case custom field that stores the model version that produced the result. */
  public static final String VERSION_FIELD_PREFIX = "ruleVersion_";
  /** The value of that field for a model that a decision service holds: the service has no versions. */
  public static final String DEPLOYED = "deployed";

  private interface Errors {
    String UNREADABLE = "Version %d of model '%s' cannot be read as DMN.";
    String NO_FILE = "The project has no .dmn file of model '%s', which describes the model of the DMN engine.";
    String UNREADABLE_FILE = "The .dmn file of model '%s' cannot be read as DMN: %s";
    String UNSUPPORTED = "%s The Business Rule Task '%s' cannot evaluate it.";
  }

  private interface Logs {
    String BY_NAME = "The Business Rule Task '%s' maps none of the inputs and results of %s: it finds them by name in "
        + "the process data, as before. Map them in its mask.";
    String VERSION_NOT_REMEMBERED = "Rule engine: version %s of model '%s' not stored on the case: %s";
  }

  private final ProgramContext context;
  private final RuleTaskElement element;

  public RuleTaskExecutor(ProgramContext context) {
    this.context = context;
    this.element = new RuleTaskElement(context);
  }

  public void execute() {
    try {
      var data = new ProcessData(context);
      RuleSelection selection = RuleSelection.of(element);
      try {
        evaluate(selection, data);
      } catch (RuleEngineException ex) {
        throw RuleErrors.of(ex, selection.model());
      }
    } catch (BpmError error) {
      throw error;
    } catch (RuleEngineException ex) {
      throw RuleErrors.of(ex, null);
    } catch (IllegalArgumentException | IllegalStateException ex) {
      throw RuleErrors.mapping(ex.getMessage(), ex);
    }
  }

  private void evaluate(RuleSelection selection, ProcessData data) {
    RuleEngineClient client = RuleEngine.client(RuleEngineConfig.fromVariables());
    if (client.editable()) {
      evaluateVersion(client, selection, data);
    } else {
      evaluateDeployed(client, selection, data);
    }
  }

  /** A JIT executor evaluates the active version; a changed .dmn file of the project is stored as a version first. */
  private void evaluateVersion(RuleEngineClient client, RuleSelection selection, ProcessData data) {
    VersionStore store = VersionStore.current();
    registerProjectFile(client, store, selection.model());
    ModelVersion active = store.active(selection.model());
    DmnModelInfo info = describe(store, active);
    EvaluateResponse response = map(selection, data, info, selection.inputNames(active, info),
        input -> Evaluator.evaluate(client, store, active, request(selection, input)));
    rememberVersion(selection.model(), String.valueOf(response.version()));
  }

  /** A decision service evaluates the model it holds, as the .dmn file of the project describes it. */
  private void evaluateDeployed(RuleEngineClient client, RuleSelection selection, ProcessData data) {
    LoadedDmn file = ProjectDmnFiles.find(Project.current(), selection.model()).map(ProjectDmnFiles::load)
        .orElseThrow(() -> RuleEngineApiException.notFound(RuleEngineApiException.MODEL_NOT_FOUND,
            Errors.NO_FILE.formatted(selection.model())));
    DmnModelInfo info = file.info();
    if (info == null) {
      throw new IllegalArgumentException(Errors.UNREADABLE_FILE.formatted(selection.model(), file.parseError()));
    }
    String name = info.name().isBlank() ? selection.model() : info.name();
    map(selection, data, info, selection.inputNames(info),
        input -> Evaluator.evaluateDeployed(client, selection.model(), name, request(selection, input)));
    rememberVersion(selection.model(), DEPLOYED);
  }

  /** Reads the inputs from the process data, lets the DMN engine evaluate them and writes its results. */
  private EvaluateResponse map(RuleSelection selection, ProcessData data, DmnModelInfo info, List<String> inputs,
      Function<Map<String, Object>, EvaluateResponse> evaluation) {
    refuseUnsupportedTypes(selection, info, inputs);
    var inputMapping = new InputMapping(element, selection);
    var resultMapping = new ResultMapping(element, selection, info);
    boolean byName = !inputMapping.mapsAny(inputs) && !resultMapping.mapsAny();
    if (byName) {
      Ivy.log().warn(Logs.BY_NAME.formatted(element.name(), selection.described()));
    }
    var types = info.inputMappedTypes();
    var input = byName ? NameMapping.input(inputs, types, data, selection.described(), element.name())
        : inputMapping.read(inputs, types, data);
    EvaluateResponse response = evaluation.apply(input);
    if (data.type() != null) {
      var results = selectedResults(response, selection);
      if (byName) {
        NameMapping.results(results, data);
      } else {
        resultMapping.write(results, data);
      }
    }
    return response;
  }

  /** A changed .dmn file of the project is stored as a new version before it is evaluated. */
  private static void registerProjectFile(RuleEngineClient client, VersionStore store, String model) {
    ProjectDmnFiles.find(Project.current(), model).map(ProjectDmnFiles::load)
        .ifPresent(dmn -> ModelDeployer.ensureRegistered(client, store, model, dmn));
  }

  private static EvaluateRequest request(RuleSelection selection, Map<String, Object> input) {
    return EvaluateRequest.builder().decision(selection.decision()).input(input).build();
  }

  /**
   * A model is checked when it is stored. A version that was stored before that, or without it, is refused here: the
   * inputs the selection needs and the results it gives are of the supported types.
   */
  private void refuseUnsupportedTypes(RuleSelection selection, DmnModelInfo info, List<String> inputs) {
    List<String> findings = UnsupportedTypes.of(info, inputs, selection.decisions(info));
    if (!findings.isEmpty()) {
      String summary = UnsupportedTypes.summary(StringUtils.capitalize(selection.described()), findings);
      throw RuleErrors.mapping(Errors.UNSUPPORTED.formatted(summary, element.name()));
    }
  }

  /** @return the results of the evaluated decisions by their names: only the selected one, or all of the model */
  private static Map<String, Object> selectedResults(EvaluateResponse response, RuleSelection selection) {
    if (selection.decision() == null) {
      return response.results();
    }
    var results = new LinkedHashMap<String, Object>();
    results.put(selection.decision(), response.results().get(selection.decision()));
    return results;
  }

  private static DmnModelInfo describe(VersionStore store, ModelVersion version) {
    DmnModelInfo info = store.describe(version);
    if (info == null) {
      throw new IllegalArgumentException(Errors.UNREADABLE.formatted(version.version(), version.model()));
    }
    return info;
  }

  /** Traceability: the case remembers which version of the model made the decision. */
  private static void rememberVersion(String model, String version) {
    try {
      var wfCase = Ivy.wfCase();
      if (wfCase != null) {
        wfCase.customFields().stringField(VERSION_FIELD_PREFIX + model).set(version);
      }
    } catch (RuntimeException ex) {
      Ivy.log().debug(Logs.VERSION_NOT_REMEMBERED.formatted(version, model, ex.getMessage()));
    }
  }
}
