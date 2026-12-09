import {
  commands,
  Disposable,
  RelativePattern,
  Uri,
  workspace,
  type ExtensionContext,
  type FileSystemWatcher,
  type WebviewView,
  type WebviewViewProvider
} from 'vscode';
import type { Messenger } from 'vscode-messenger';
import type { WebviewIdMessageParticipant } from 'vscode-messenger-common';
import { createWebViewContent, webviewRoot } from '../page/webview-helper';
import type { ProcessElement } from '../designer';
import { ReadyNotification, StateNotification, type ViewState } from './rule-mapping-protocol';
import { findRuleTask } from './rule-task';

export const RULE_MAPPING_VIEW = 'dmnRuleEngine.ruleMapping';
const WEBVIEW = 'rule-mapping';

const processName = (uri: Uri) =>
  uri.path
    .split('/')
    .pop()
    ?.replace(/\.p\.json$/, '') ?? '';

/**
 * The Rule Mapping view: opens when a Business Rule Task is selected in a process editor and shows it. It reads the
 * element from its process file, and again when the file changes, e.g. after an edit of the inscription.
 */
export class RuleMappingView implements WebviewViewProvider, Disposable {
  private view?: WebviewView;
  private participant?: WebviewIdMessageParticipant;
  private viewListeners: Disposable[] = [];
  private state: ViewState = { kind: 'noRuleTask' };
  private selected?: ProcessElement;
  private watcher?: FileSystemWatcher;
  private watched?: string;
  private reads = 0;

  constructor(
    private readonly context: ExtensionContext,
    private readonly messenger: Messenger
  ) {}

  resolveWebviewView(view: WebviewView) {
    this.disposeView();
    this.view = view;
    view.webview.options = { enableScripts: true, localResourceRoots: [webviewRoot(this.context, WEBVIEW)] };
    this.participant = this.messenger.registerWebviewView(view);
    const fromView = { sender: this.participant };
    this.viewListeners = [
      this.messenger.onNotification(ReadyNotification, () => this.post(), fromView),
      view.onDidDispose(() => {
        if (this.view === view) {
          this.disposeView();
        }
      })
    ];
    view.webview.html = createWebViewContent(this.context, view.webview, WEBVIEW);
  }

  /** The Designer does not share its selection: this view cannot show anything. */
  noDesigner() {
    this.state = { kind: 'noDesigner' };
    this.post();
  }

  /** A new selection in a process editor: a Business Rule Task opens this view. */
  async select(element?: ProcessElement) {
    this.selected = element;
    this.watch(element);
    await this.read(true);
  }

  private async read(reveal: boolean) {
    const element = this.selected;
    const read = ++this.reads;
    const uri = element && Uri.parse(element.uri);
    const task = uri && (await this.ruleTask(uri, element.pid));
    if (read !== this.reads) {
      // a newer selection or change
      return;
    }
    this.state = task && uri ? { kind: 'ruleTask', process: processName(uri), task } : { kind: 'noRuleTask' };
    this.post();
    if (task && reveal) {
      await this.reveal();
    }
  }

  private async ruleTask(uri: Uri, pid: string) {
    try {
      const content = new TextDecoder().decode(await workspace.fs.readFile(uri));
      return findRuleTask(JSON.parse(content), pid);
    } catch {
      return undefined;
    }
  }

  private watch(element?: ProcessElement) {
    const uri = element && Uri.parse(element.uri);
    if (uri?.toString() === this.watched) {
      return;
    }
    this.watcher?.dispose();
    this.watcher = undefined;
    this.watched = uri?.toString();
    if (uri) {
      this.watcher = workspace.createFileSystemWatcher(new RelativePattern(Uri.joinPath(uri, '..'), uri.path.split('/').pop() ?? ''));
      this.watcher.onDidChange(() => this.read(false));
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
    this.watcher?.dispose();
  }
}
