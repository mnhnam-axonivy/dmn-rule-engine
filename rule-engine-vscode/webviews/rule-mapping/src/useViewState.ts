import { useEffect, useState } from 'react';
import { HOST_EXTENSION } from 'vscode-messenger-common';
import type { Messenger } from 'vscode-messenger-webview';
import {
  NewRuleNotification,
  ReadyNotification,
  SetMappingNotification,
  StateNotification,
  type MappingChange,
  type ViewState
} from './protocol';

/** The state the extension sends: once this view is ready, on every new selection and after every change. */
export const useViewState = (messenger: Messenger) => {
  const [state, setState] = useState<ViewState>({ kind: 'noRuleTask' });
  useEffect(() => {
    messenger.onNotification(StateNotification, setState);
    messenger.sendNotification(ReadyNotification, HOST_EXTENSION);
  }, [messenger]);
  /** The object of the inputs or of the results; the empty value removes it. */
  const setObject = (change: MappingChange) => messenger.sendNotification(SetMappingNotification, HOST_EXTENSION, change);
  const newRule = () => messenger.sendNotification(NewRuleNotification, HOST_EXTENSION);
  return { state, setObject, newRule };
};
