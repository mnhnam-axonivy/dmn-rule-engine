import { useEffect, useState } from 'react';
import { HOST_EXTENSION } from 'vscode-messenger-common';
import type { Messenger } from 'vscode-messenger-webview';
import { ReadyNotification, SetMappingNotification, StateNotification, type ViewState } from './protocol';

/** The state the extension sends: once this view is ready, on every new selection and after every change. */
export const useViewState = (messenger: Messenger) => {
  const [state, setState] = useState<ViewState>({ kind: 'noRuleTask' });
  useEffect(() => {
    messenger.onNotification(StateNotification, setState);
    messenger.sendNotification(ReadyNotification, HOST_EXTENSION);
  }, [messenger]);
  /** A mapping of its own; the empty value removes it. */
  const setMapping = (key: string, value: string) => messenger.sendNotification(SetMappingNotification, HOST_EXTENSION, { key, value });
  return { state, setMapping };
};
