import {
  commands,
  Disposable,
  l10n,
  RelativePattern,
  Uri,
  window,
  workspace,
  type ExtensionContext,
  type FileSystemWatcher,
  type WebviewView,
  type WebviewViewProvider
} from 'vscode';
import type { Messenger } from 'vscode-messenger';
import type { WebviewIdMessageParticipant } from 'vscode-messenger-common';
import type { DesignerApi, ProcessElement } from '../designer';
import { projectDataClasses } from '../data-classes/project-data-classes';
import { ivyProjects } from '../ivy-projects';
import { newRuleFile } from '../new-dmn-rule';
import { openDmnRulePage } from '../page/dmn-rule-page';
import { createWebViewContent, webviewRoot } from '../page/webview-helper';
import { projectOf } from '../project-paths';
import { parseDmn, type DmnModel } from './dmn-model';
import { mappingView, OBJECT_KEYS, parseChoice, RULE_TASK_CLASS } from './mapping-view';
import {
  NewRuleNotification,
  ReadyNotification,
  SetMappingNotification,
  StateNotification,
  type MappingChange,
  type ViewState
} from './rule-mapping-protocol';
import { elementName } from './rule-task';

export const RULE_MAPPING_VIEW = 'dmnRuleEngine.ruleMapping';
const WEBVIEW = 'rule-mapping';
// as ProjectDmnFiles of rule-engine lists them
const IGNORED_FOLDERS = '**/{target,classes,node_modules}/**';

const processName = (uri: Uri) =>
  uri.path
    .split('/')
    .pop()
    ?.replace(/\.p\.json$/, '') ?? '';

const messageOf = (error: unknown) => (error instanceof Error ? error.message : String(error));

/**
 * The Rule Mapping view: opens when a Business Rule Task is selected in a process editor and maps its inputs and results
 * on their own. The Designer reads the task, its process data and saves its mapping through its engine; the model comes
 * from its .dmn file. The view reads all again when the process file or a .dmn file changes.
 */
export class RuleMappingView implements WebviewViewProvider, Disposable {
  private view?: WebviewView;
  private participant?: WebviewIdMessageParticipant;
  private viewListeners: Disposable[] = [];
  private state: ViewState = { kind: 'noRuleTask' };
  private designer?: DesignerApi;
  private selected?: ProcessElement;
  private processWatcher?: FileSystemWatcher;
  private watched?: string;
  private readonly modelWatcher: FileSystemWatcher;
  private loads = 0;

  constructor(
    private readonly context: ExtensionContext,
    private readonly messenger: Messenger
  ) {
    this.modelWatcher = workspace.createFileSystemWatcher('**/*.dmn');
    const reload = () => this.state.kind === 'mapping' && this.load(false);
    this.modelWatcher.onDidChange(reload);
    this.modelWatcher.onDidCreate(reload);
    this.modelWatcher.onDidDelete(reload);
  }

  resolveWebviewView(view: WebviewView) {
    this.disposeView();
    this.view = view;
    view.webview.options = { enableScripts: true, localResourceRoots: [webviewRoot(this.context, WEBVIEW)] };
    this.participant = this.messenger.registerWebviewView(view);
    const fromView = { sender: this.participant };
    this.viewListeners = [
      this.messenger.onNotification(ReadyNotification, () => this.post(), fromView),
      this.messenger.onNotification(SetMappingNotification, change => this.save(change), fromView),
      this.messenger.onNotification(NewRuleNotification, () => this.newRule(), fromView),
      view.onDidDispose(() => {
        if (this.view === view) {
          this.disposeView();
        }
      })
    ];
    view.webview.html = createWebViewContent(this.context, view.webview, WEBVIEW);
  }

  /** The API of the Designer; without it, this view cannot show anything. */
  setDesigner(designer?: DesignerApi) {
    this.designer = designer;
    if (!designer) {
      this.show({ kind: 'noDesigner' });
    }
  }

  /** A new selection in a process editor: a Business Rule Task opens this view. */
  async select(element?: ProcessElement) {
    this.selected = element;
    this.watch(element);
    await this.load(true);
  }

  private async load(reveal: boolean) {
    const element = this.selected;
    const designer = this.designer;
    const load = ++this.loads;
    // a newer selection or change wins
    const current = () => load === this.loads;
    if (!designer) {
      this.show({ kind: 'noDesigner' });
      return;
    }
    if (!element) {
      this.show({ kind: 'noRuleTask' });
      return;
    }
    try {
      const config = await designer.programConfig(element);
      if (!current()) {
        return;
      }
      if (config?.javaClass !== RULE_TASK_CLASS) {
        this.show({ kind: 'noRuleTask' });
        return;
      }
      if (reveal) {
        if (this.state.kind !== 'mapping') {
          this.show({ kind: 'loading' });
        }
        void this.reveal();
      }
      const uri = Uri.parse(element.uri);
      const choice = parseChoice(config.userConfig.decision);
      const [info, model, name] = await Promise.all([
        designer.processData(element),
        choice ? this.model(uri, choice.model) : undefined,
        this.elementName(uri, element.pid)
      ]);
      if (current()) {
        const source = {
          name,
          process: processName(uri),
          pid: element.pid,
          userConfig: config.userConfig,
          readonly: config.readonly,
          model
        };
        this.show({ kind: 'mapping', view: mappingView(source, info) });
      }
    } catch (error) {
      if (current()) {
        this.show({ kind: 'error', message: messageOf(error) });
      }
    }
  }

  /** The .dmn file of the model in the project of the process, else in another project, as rule-engine finds it. */
  private async model(process: Uri, model: string): Promise<DmnModel | 'unreadable' | undefined> {
    const files = await workspace.findFiles(`**/${model}.dmn`, IGNORED_FOLDERS);
    const project = projectOf(process.fsPath, await ivyProjects());
    const file = files.find(candidate => project && projectOf(candidate.fsPath, [project])) ?? files[0];
    if (!file) {
      return undefined;
    }
    try {
      return parseDmn(new TextDecoder().decode(await workspace.fs.readFile(file)));
    } catch {
      return 'unreadable';
    }
  }

  private async elementName(process: Uri, pid: string) {
    try {
      return elementName(JSON.parse(new TextDecoder().decode(await workspace.fs.readFile(process))), pid) ?? '';
    } catch {
      return '';
    }
  }

  /**
   * A new rule for the selected task, in the project of its process: its data classes come from the project of the
   * task, and its decision becomes the decision of the task.
   */
  private async newRule() {
    const element = this.selected;
    const designer = this.designer;
    if (!element || !designer) {
      return;
    }
    const process = Uri.parse(element.uri);
    const project = projectOf(process.fsPath, await ivyProjects());
    if (!project) {
      void window.showErrorMessage(l10n.t('The process {0} is not in an Axon Ivy project of the workspace.', process.fsPath));
      return;
    }
    const file = await newRuleFile(project);
    if (!file) {
      return;
    }
    openDmnRulePage(this.context, this.messenger, {
      ...file,
      dataClasses: () => projectDataClasses(designer, { app: element.app, project: element.project }),
      onCreated: decision => designer.saveProgramConfig(element, { decision: `${file.model}#${decision}` })
    });
  }

  private async save({ key, value }: MappingChange) {
    const element = this.selected;
    // the view chooses the objects of the task, nothing else of its configuration
    if (!element || !this.designer || !OBJECT_KEYS.includes(key)) {
      return;
    }
    try {
      await this.designer.saveProgramConfig(element, { [key]: value });
    } catch (error) {
      void window.showErrorMessage(l10n.t('Cannot save the mapping: {0}', messageOf(error)));
    }
    await this.load(false);
  }

  private watch(element?: ProcessElement) {
    const uri = element && Uri.parse(element.uri);
    if (uri?.toString() === this.watched) {
      return;
    }
    this.processWatcher?.dispose();
    this.processWatcher = undefined;
    this.watched = uri?.toString();
    if (uri) {
      this.processWatcher = workspace.createFileSystemWatcher(
        new RelativePattern(Uri.joinPath(uri, '..'), uri.path.split('/').pop() ?? '')
      );
      this.processWatcher.onDidChange(() => this.load(false));
    }
  }

  /** Shows the view and leaves the focus in the process editor. */
  private async reveal() {
    if (this.view) {
      if (!this.view.visible) {
        this.view.show(true);
      }
      return;
    }
    try {
      await commands.executeCommand(`${RULE_MAPPING_VIEW}.open`, { preserveFocus: true });
    } catch {
      await commands.executeCommand(`${RULE_MAPPING_VIEW}.focus`);
    }
  }

  private show(state: ViewState) {
    this.state = state;
    this.post();
  }

  private post() {
    if (this.participant) {
      this.messenger.sendNotification(StateNotification, this.participant, this.state);
    }
  }

  private disposeView() {
    this.viewListeners.forEach(listener => listener.dispose());
    this.viewListeners = [];
    this.view = undefined;
    this.participant = undefined;
  }

  dispose() {
    this.disposeView();
    this.processWatcher?.dispose();
    this.modelWatcher.dispose();
  }
}
