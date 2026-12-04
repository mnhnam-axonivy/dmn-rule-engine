import { ThemeProvider } from '@axonivy/ui-components';
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { Messenger, type VsCodeApi } from 'vscode-messenger-webview';
import { initTranslation } from './i18n';
import { RuleMapping } from './RuleMapping';
import './vscode-colors.css';
import './index.css';

declare function acquireVsCodeApi(): VsCodeApi;

const messenger = new Messenger(acquireVsCodeApi());
messenger.start();

const rootElement = document.getElementById('root');
if (!rootElement) {
  throw new Error('Root element not found');
}
initTranslation();
createRoot(rootElement).render(
  <StrictMode>
    <ThemeProvider disabled={true}>
      <RuleMapping messenger={messenger} />
    </ThemeProvider>
  </StrictMode>
);
