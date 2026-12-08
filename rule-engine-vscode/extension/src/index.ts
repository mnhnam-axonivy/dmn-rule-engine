import { window, type ExtensionContext } from 'vscode';
import { Messenger } from 'vscode-messenger';
import { designerApi } from './designer';
import { RULE_MAPPING_VIEW, RuleMappingView } from './rule-mapping/rule-mapping-view';
import { registerRuleTaskCommands } from './rule-task-commands';

export const activate = (context: ExtensionContext) => {
  const messenger = new Messenger({ ignoreHiddenViews: false });
  const ruleMapping = new RuleMappingView(context, messenger);
  const designer = designerApi();
  context.subscriptions.push(
    window.registerWebviewViewProvider(RULE_MAPPING_VIEW, ruleMapping),
    ruleMapping,
    ...registerRuleTaskCommands(context, messenger, designer, ruleMapping)
  );
  void designer.then(api => ruleMapping.setDesigner(api));
};
