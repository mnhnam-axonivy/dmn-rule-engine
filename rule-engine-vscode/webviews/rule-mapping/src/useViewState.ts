import { useEffect, useState } from 'react';
import { HOST_EXTENSION } from 'vscode-messenger-common';
import type { Messenger } from 'vscode-messenger-webview';
import { ReadyNotification, StateNotification, type ViewState } from './protocol';

/** The state the extension sends: once this view is ready, and on every new selection. */
export const useViewState = (messenger: Messenger) => {
  const [state, setState] = useState<ViewState>({ kind: 'noRuleTask' });
  useEffect(() => {
    messenger.onNotification(StateNotification, setState);
    messenger.sendNotification(ReadyNotification, HOST_EXTENSION);
  }, [messenger]);
  return state;
};
