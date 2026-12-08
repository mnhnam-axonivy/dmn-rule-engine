import fs from 'fs';
import { l10n, Uri, window, workspace } from 'vscode';
import { generateTemplate } from './dmn/dmn-generator';
import { isRuleName } from './rule-name';

const DMN_FOLDER = 'dmn';

const dmnRuleUri = (project: string, name: string) => Uri.joinPath(Uri.file(project), DMN_FOLDER, `${name}.dmn`);

const validateName = (project: string, name: string) => {
  if (!isRuleName(name)) {
    return l10n.t('Only letters, digits, and underscores are allowed -- Separate by single "." or "-" -- No spaces -- Cannot be empty');
  }
  const rule = dmnRuleUri(project, name);
  return fs.existsSync(rule.fsPath) ? l10n.t('A DMN rule with this name already exists: {0}', workspace.asRelativePath(rule)) : undefined;
};

/**
 * Asks for a name and writes dmn/<name>.dmn into the project with a default table.
 *
 * @returns the rule file and its model; undefined if no name was given
 */
export const newRuleFile = async (project: string) => {
  const name = await window.showInputBox({
    title: l10n.t('New DMN Rule'),
    placeHolder: l10n.t('Enter a rule name, e.g. member-discount'),
    validateInput: typed => validateName(project, typed)
  });
  if (!name) {
    return undefined;
  }
  const uri = dmnRuleUri(project, name);
  await workspace.fs.createDirectory(Uri.joinPath(Uri.file(project), DMN_FOLDER));
  await workspace.fs.writeFile(uri, new TextEncoder().encode(generateTemplate(name)));
  return { uri, model: name };
};
