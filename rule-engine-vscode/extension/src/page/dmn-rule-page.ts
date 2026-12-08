import { commands, type ExtensionContext, l10n, Uri, ViewColumn, window, workspace } from 'vscode';
import type { Messenger } from 'vscode-messenger';
import type { DataClass } from '../data-classes/data-class';
import { parseDmn } from '../rule-mapping/dmn-model';
import { pageDataClasses, ruleDmn } from './page-data';
import { ApplyRequest, PageDataRequest, SkipNotification } from './page-protocol';
import { createWebViewContent, webviewRoot } from './webview-helper';

/**
 * A new rule file, by the name of its model.
 *
 * @param dataClasses the data classes of its project
 * @param onCreated after its decision table is written, with the name of its decision
 */
export type RuleFile = {
  uri: Uri;
  model: string;
  dataClasses: () => Promise<DataClass[]>;
  onCreated: (decision: string) => Promise<unknown>;
};

/** The page to choose the input and the output data class of a new rule. The rule file opens when the page closes. */
export const openDmnRulePage = (context: ExtensionContext, messenger: Messenger, rule: RuleFile) => {
  const root = webviewRoot(context, 'dmn-rule-page');
  const panel = window.createWebviewPanel('dmnRuleEngine.dmnRulePage', l10n.t('DMN Rule {0}', rule.model), ViewColumn.Active, {
    enableScripts: true,
    retainContextWhenHidden: true,
    localResourceRoots: [root]
  });
  const fromPage = { sender: messenger.registerWebviewPanel(panel) };
  const { dataClasses } = rule;
  const handlers = [
    messenger.onRequest(PageDataRequest, async () => ({ model: rule.model, dataClasses: pageDataClasses(await dataClasses()) }), fromPage),
    messenger.onRequest(
      ApplyRequest,
      async ({ input, output }) => {
        const result = ruleDmn(rule.model, input, output, await dataClasses());
        if (result.withoutFields) {
          return { error: l10n.t('{0} has no field that can be a column of a decision table.', result.withoutFields) };
        }
        const dmn = result.dmn ?? '';
        await workspace.fs.writeFile(rule.uri, new TextEncoder().encode(dmn));
        const decision = parseDmn(dmn).decisions[0]?.name;
        if (decision) {
          await rule
            .onCreated(decision)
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
