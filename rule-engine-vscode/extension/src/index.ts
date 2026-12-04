import { commands, window, type ExtensionContext } from 'vscode';
import { Messenger } from 'vscode-messenger';
import { NEW_DMN_RULE_COMMAND, newDmnRule } from './new-dmn-rule';
import { openDmnRulePage } from './page/dmn-rule-page';
import { designerApi } from './rule-mapping/designer';
import { RULE_MAPPING_VIEW, RuleMappingView } from './rule-mapping/rule-mapping-view';

export const activate = (context: ExtensionContext) => {
  const messenger = new Messenger({ ignoreHiddenViews: false });
  const ruleMapping = new RuleMappingView(context, messenger);
  context.subscriptions.push(
    commands.registerCommand(NEW_DMN_RULE_COMMAND, (selected?: unknown) =>
      newDmnRule(selected, rule => openDmnRulePage(context, messenger, rule))
    ),
    window.registerWebviewViewProvider(RULE_MAPPING_VIEW, ruleMapping),
    ruleMapping
  );
  void designerApi().then(api => {
    if (api) {
      context.subscriptions.push(api.onDidChangeSelectedElement(element => ruleMapping.select(element)));
    } else {
      ruleMapping.noDesigner();
    }
  });
};
