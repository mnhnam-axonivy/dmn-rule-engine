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
  /** Mappings by their keys; an empty value removes one. */
  const setMappings = (values: Record<string, string>) => messenger.sendNotification(SetMappingNotification, HOST_EXTENSION, { values });
  return { state, setMappings };
};
