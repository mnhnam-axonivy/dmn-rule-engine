import { commands, type ExtensionContext, l10n, Uri, ViewColumn, window, workspace } from 'vscode';
import type { Messenger } from 'vscode-messenger';
import { processDataClasses, processObjects } from '../data-classes/data-class';
import { parseDmn } from '../rule-mapping/dmn-model';
import type { VariableInfo } from '../rule-mapping/java-type-check';
import { pageObjects, ruleDmn } from './page-data';
import { ApplyRequest, PageDataRequest, SkipNotification } from './page-protocol';
import { createWebViewContent, webviewRoot } from './webview-helper';

/** What the new rule is for its task: its decision, and the objects of the process data it reads and fills. */
export type RuleChoice = { decision: string; input: string; output: string };

/**
 * A new rule file of a task, by the name of its model.
 *
 * @param processData the process data of the task
 * @param onCreated after its decision table is written
 */
export type RuleFile = {
  uri: Uri;
  model: string;
  processData: () => Promise<VariableInfo>;
  onCreated: (choice: RuleChoice) => Promise<unknown>;
};

/**
 * The page to choose the input and the output object of a new rule among the process data of its task. The rule file
 * opens when the page closes.
 */
export const openDmnRulePage = (context: ExtensionContext, messenger: Messenger, rule: RuleFile) => {
  const root = webviewRoot(context, 'dmn-rule-page');
  const panel = window.createWebviewPanel('dmnRuleEngine.dmnRulePage', l10n.t('DMN Rule {0}', rule.model), ViewColumn.Active, {
    enableScripts: true,
    retainContextWhenHidden: true,
    localResourceRoots: [root]
  });
  const fromPage = { sender: messenger.registerWebviewPanel(panel) };
  // read once: the page and the table use the same process data
  const processData = rule.processData().then(info => ({ dataClasses: processDataClasses(info), objects: processObjects(info) }));
  const handlers = [
    messenger.onRequest(
      PageDataRequest,
      async () => {
        const { dataClasses, objects } = await processData;
        return { model: rule.model, objects: pageObjects(objects, dataClasses) };
      },
      fromPage
    ),
    messenger.onRequest(
      ApplyRequest,
      async ({ input, output }) => {
        const { dataClasses, objects } = await processData;
        const dataClassOf = (path: string) => objects.find(object => object.path === path)?.dataClass ?? '';
        const result = ruleDmn(rule.model, dataClassOf(input), dataClassOf(output), dataClasses);
        if (result.withoutFields) {
          return { error: l10n.t('{0} has no field that can be a column of a decision table.', result.withoutFields) };
        }
        const dmn = result.dmn ?? '';
        await workspace.fs.writeFile(rule.uri, new TextEncoder().encode(dmn));
        const decision = parseDmn(dmn).decisions[0]?.name;
        if (decision) {
          await rule
            .onCreated({ decision, input, output })
            .catch((error: unknown) =>
              window.showErrorMessage(
                l10n.t(
                  'Cannot choose the new rule as the decision of the task: {0}',
                  error instanceof Error ? error.message : String(error)
                )
              )
            );
        }
        // after the answer is sent
        setTimeout(() => panel.dispose());
        return {};
      },
      fromPage
    ),
    messenger.onNotification(SkipNotification, () => panel.dispose(), fromPage)
  ];
  panel.onDidDispose(() => {
    handlers.forEach(handler => handler.dispose());
    commands.executeCommand('vscode.open', rule.uri);
  });
  panel.webview.html = createWebViewContent(context, panel.webview, 'dmn-rule-page');
};
