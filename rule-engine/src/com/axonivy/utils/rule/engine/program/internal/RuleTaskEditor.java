package com.axonivy.utils.rule.engine.program.internal;

import java.util.List;

import ch.ivyteam.ivy.application.project.Project;
import ch.ivyteam.ivy.process.program.ui.ProgramUiBuilder;

/**
 * The inscription mask of the Business Rule Task: the decision, the object its inputs come from and the object its
 * results go to. Inputs and results find the fields of these objects by their names, so the mask is the same for
 * every decision: the inscription API builds it without the configuration of the element.
 */
public class RuleTaskEditor {

  public static final String DECISION_GROUP = "📋 Decision";
  public static final String INPUT_GROUP = "📥 Input";
  public static final String OUTPUT_GROUP = "📤 Output";
  public static final String DECISION_HELP = String.join("\n",
      "A decision of a .dmn file of this project.",
      "New file: Axon Ivy > New > DMN Rule in the menu of the project.");
  public static final String INPUT_HELP = "Each input reads the field with its name, e.g. in.order. Other fields: "
      + "Rule Mapping panel.";
  public static final String OUTPUT_HELP = "Each result fills the field with its name, e.g. in.order. Other fields: "
      + "Rule Mapping panel.";
  public static final String INPUT_LABEL = "Read inputs from:";
  public static final String OUTPUT_LABEL = "Map result to:";
  public static final String NOT_SUPPORTED = EditorTexts.NOT_SUPPORTED;
  private static final String DECISION_LABEL = "DMN decision:";

  public void editor(ProgramUiBuilder ui) {
    List<ProjectModel> models = ProjectModel.of(currentProject());
    ui.group(DECISION_GROUP)
        .add(ui.multiSelect(Conf.DECISION)
            .label(DECISION_LABEL)
            .items(DecisionItems.of(models))
            .create())
        .add(ui.label(DECISION_HELP).multiline().create())
        .create();
    ui.group(INPUT_GROUP)
        .add(ui.label(INPUT_HELP).multiline().create())
        .add(ui.scriptField(Conf.INPUT)
            .label(INPUT_LABEL)
            .requireType(Object.class)
            .create())
        .create();
    ui.group(OUTPUT_GROUP)
        .add(ui.label(OUTPUT_HELP).multiline().create())
        .add(ui.scriptField(Conf.OUTPUT)
            .label(OUTPUT_LABEL)
            .requireType(Object.class)
            .create())
        .create();
  }

  private static Project currentProject() {
    try {
      return Project.current();
    } catch (RuntimeException ex) {
      return null;
    }
  }
}
