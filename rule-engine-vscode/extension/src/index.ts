import { window, type ExtensionContext } from 'vscode';
import { Messenger } from 'vscode-messenger';
import { designerApi } from './designer';
import { RULE_MAPPING_VIEW, RuleMappingView } from './rule-mapping/rule-mapping-view';

export const activate = (context: ExtensionContext) => {
  const messenger = new Messenger({ ignoreHiddenViews: false });
  const ruleMapping = new RuleMappingView(context, messenger);
  context.subscriptions.push(window.registerWebviewViewProvider(RULE_MAPPING_VIEW, ruleMapping), ruleMapping);
  void designerApi().then(api => {
    ruleMapping.setDesigner(api);
    if (api) {
      context.subscriptions.push(api.onDidChangeSelectedElement(element => ruleMapping.select(element)));
    }
  });
};
