import { commands, type Disposable } from 'vscode';
import type { ProcessElement } from './designer';
import type { RuleMappingView } from './rule-mapping/rule-mapping-view';

/** The command of the button Rule Mapping of the mask of a DMN Rule, see RuleTaskEditor of rule-engine. */
export const SHOW_RULE_MAPPING = 'dmnRuleEngine.showRuleMapping';

const isProcessElement = (arg: unknown): arg is ProcessElement => {
  const element = arg as Partial<ProcessElement> | undefined;
  return (['app', 'project', 'pid', 'uri'] as const).every(key => typeof element?.[key] === 'string');
};

/** The Designer runs the command with the element of the button: the Rule Mapping view opens for it. */
export const registerRuleTaskCommands = (ruleMapping: RuleMappingView): Disposable[] => [
  commands.registerCommand(SHOW_RULE_MAPPING, async (element: unknown) => {
    if (isProcessElement(element)) {
      await ruleMapping.select(element);
    }
  })
];
