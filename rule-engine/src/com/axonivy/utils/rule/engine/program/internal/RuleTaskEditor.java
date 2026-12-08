package com.axonivy.utils.rule.engine.program.internal;

import java.util.List;

import ch.ivyteam.ivy.application.project.Project;
import ch.ivyteam.ivy.process.program.ui.ProgramUiBuilder;

/**
 * The inscription mask of the Business Rule Task: the decision. The object its inputs come from and the object its
 * results go to are chosen in the DMN Rules view of the VS Code extension, which shows how the inputs and results of
 * the decision find their fields by name; the mask is the same for every decision, as the inscription API builds it
 * without the configuration of the element.
 */
public class RuleTaskEditor {

  public static final String DECISION_GROUP = "📋 Decision";
  public static final String DECISION_HELP = String.join("\n",
      "A decision of a .dmn file of this project.",
      "New file: Axon Ivy > New > DMN Rule in the menu of the project.",
      "Its inputs and results: Rule Mapping, in the DMN Rules view of VS Code.");
  public static final String NOT_SUPPORTED = EditorTexts.NOT_SUPPORTED;
  private static final String DECISION_LABEL = "DMN decision:";

  /**
   * The button runs a command of the VS Code extension with the element; the inscription API has no button yet, so a
   * label in this form stands for one, see the inscription view of the process editor.
   */
  public static final String RULE_MAPPING_BUTTON = "button: Rule Mapping | axonivy.dmn-rule-engine+dmnRuleEngine.showRuleMapping";

  public void editor(ProgramUiBuilder ui) {
    List<ProjectModel> models = ProjectModel.of(currentProject());
    ui.group(DECISION_GROUP)
        .add(ui.multiSelect(Conf.DECISION)
            .label(DECISION_LABEL)
            .items(DecisionItems.of(models))
            .create())
        .add(ui.label(RULE_MAPPING_BUTTON).create())
        .add(ui.label(DECISION_HELP).multiline().create())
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
