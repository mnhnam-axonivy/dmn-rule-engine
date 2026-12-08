import { commands, l10n, Uri, window, type Disposable, type ExtensionContext } from 'vscode';
import type { Messenger } from 'vscode-messenger';
import type { DesignerApi, ProcessElement } from './designer';
import { ivyProjects } from './ivy-projects';
import { newRuleFile } from './new-dmn-rule';
import { openDmnRulePage } from './page/dmn-rule-page';
import { projectOf } from './project-paths';
import type { RuleMappingView } from './rule-mapping/rule-mapping-view';

/** The commands of the buttons of the mask of a Business Rule Task, see RuleTaskEditor of rule-engine. */
export const NEW_DMN_RULE = 'dmnRuleEngine.newDmnRule';
export const SHOW_RULE_MAPPING = 'dmnRuleEngine.showRuleMapping';

/** What a new rule sets in the configuration of its Business Rule Task: its decision and the objects it reads and fills. */
export type RuleTaskValues = { decision: string; input: string; output: string };

/**
 * A new rule for a Business Rule Task, in the project of its process, from the data classes of its process data.
 *
 * @returns the values of the task for the new rule; undefined if none was created
 */
export const newRuleForTask = async (
  context: ExtensionContext,
  messenger: Messenger,
  designer: DesignerApi,
  element: ProcessElement
): Promise<RuleTaskValues | undefined> => {
  const process = Uri.parse(element.uri);
  const project = projectOf(process.fsPath, await ivyProjects());
  if (!project) {
    void window.showErrorMessage(l10n.t('The process {0} is not in an Axon Ivy project of the workspace.', process.fsPath));
    return undefined;
  }
  const file = await newRuleFile(project);
  if (!file) {
    return undefined;
  }
  const choice = await openDmnRulePage(context, messenger, { ...file, processData: () => designer.processData(element) });
  return choice && { ...choice, decision: `${file.model}#${choice.decision}` };
};

const isProcessElement = (arg: unknown): arg is ProcessElement => {
  const element = arg as Partial<ProcessElement> | undefined;
  return (['app', 'project', 'pid', 'uri'] as const).every(key => typeof element?.[key] === 'string');
};

/**
 * The Designer runs these commands with the element of the button and saves the values they answer into its
 * configuration.
 */
export const registerRuleTaskCommands = (
  context: ExtensionContext,
  messenger: Messenger,
  designer: Promise<DesignerApi | undefined>,
  ruleMapping: RuleMappingView
): Disposable[] => [
  commands.registerCommand(NEW_DMN_RULE, async (element: unknown) => {
    const api = await designer;
    return api && isProcessElement(element) ? newRuleForTask(context, messenger, api, element) : undefined;
  }),
  commands.registerCommand(SHOW_RULE_MAPPING, async (element: unknown) => {
    if (isProcessElement(element)) {
      await ruleMapping.select(element);
    }
  })
];
