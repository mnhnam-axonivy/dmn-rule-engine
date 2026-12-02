import { commands, type ExtensionContext } from 'vscode';
import { NEW_DMN_RULE_COMMAND, newDmnRule } from './new-dmn-rule';

export const activate = (context: ExtensionContext) => {
  context.subscriptions.push(commands.registerCommand(NEW_DMN_RULE_COMMAND, newDmnRule));
};
