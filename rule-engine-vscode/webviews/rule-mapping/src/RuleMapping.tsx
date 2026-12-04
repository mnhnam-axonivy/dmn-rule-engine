import {
  Flex,
  Input,
  Message,
  PanelMessage,
  Spinner,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow
} from '@axonivy/ui-components';
import { IvyIcons } from '@axonivy/ui-icons';
import type { TFunction } from 'i18next';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import type { Messenger } from 'vscode-messenger-webview';
import type { Fallback, MappingRow, MappingView, Problem } from './protocol';
import { useViewState } from './useViewState';

const FIELDS = 'rule-mapping-fields';

/** Where the row goes without a mapping of its own. */
const fallbackText = (t: TFunction, fallback: Fallback) => {
  switch (fallback.kind) {
    case 'field':
      return t('fallbackField', { target: fallback.target });
    case 'itself':
      return t('fallbackItself', { target: fallback.target });
    case 'whole':
      return t('fallbackWhole', { target: fallback.target });
    case 'entries':
      return t('fallbackEntries', { target: fallback.target });
    case 'calculation':
      return t('fallbackCalculation', { target: fallback.target });
    case 'notWritten':
      return t('fallbackNotWritten');
    default:
      return '';
  }
};

const problemText = (t: TFunction, { code, params }: Problem) => {
  switch (code) {
    case 'noObject':
      return t('problemNoObject');
    case 'noField':
      return t('problemNoField', params);
    case 'notAField':
      return t('problemNotAField', params);
    case 'objectNotAField':
      return t('problemObjectNotAField', params);
    case 'wrongType':
      return params.at ? t('problemWrongTypeAt', params) : t('problemWrongType', params);
    case 'missingComponent':
      return t('problemMissingComponent', params);
    case 'notInModel':
      return t('problemNotInModel', params);
  }
};

const viewMessageText = (t: TFunction, { code, params }: NonNullable<MappingView['message']>) => {
  switch (code) {
    case 'noDecision':
      return t('messageNoDecision');
    case 'noModel':
      return t('messageNoModel', params);
    case 'unreadableModel':
      return t('messageUnreadableModel', params);
    case 'noDecisionInModel':
      return t('messageNoDecisionInModel', params);
  }
};

/** The mapping of a row: saved when the field is left or Enter is pressed; Escape restores it. */
const MappingField = ({ row, readonly, onChange }: { row: MappingRow; readonly: boolean; onChange: (value: string) => void }) => {
  const { t } = useTranslation();
  const [value, setValue] = useState(row.value);
  const commit = () => {
    if (value.trim() !== row.value) {
      onChange(value.trim());
    }
  };
  return (
    <Flex direction='column' gap={1}>
      <Input
        value={value}
        list={FIELDS}
        disabled={readonly}
        placeholder={fallbackText(t, row.fallback)}
        aria-label={row.name}
        onChange={event => setValue(event.target.value)}
        onBlur={commit}
        onKeyDown={event => {
          if (event.key === 'Enter') {
            commit();
          } else if (event.key === 'Escape') {
            setValue(row.value);
          }
        }}
      />
      {row.problems.map(problem => (
        <Message key={`${problem.code} ${JSON.stringify(problem.params)}`} variant={problem.severity} message={problemText(t, problem)} />
      ))}
    </Flex>
  );
};

const MappingTable = ({
  title,
  column,
  rows,
  readonly,
  onChange
}: {
  title: string;
  column: string;
  rows: MappingRow[];
  readonly: boolean;
  onChange: (key: string, value: string) => void;
}) => {
  const { t } = useTranslation();
  return (
    <Flex direction='column' gap={1} className='min-w-80 flex-1'>
      <h3 className='m-0 text-sm font-semibold'>{title}</h3>
      <Table>
        <TableHeader>
          <TableRow>
            <TableHead>{column}</TableHead>
            <TableHead>{t('type')}</TableHead>
            <TableHead className='w-1/2'>{t('processData')}</TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {rows.map(row => (
            <TableRow key={row.key}>
              <TableCell className='align-top'>{row.name}</TableCell>
              <TableCell className='align-top text-n700'>{row.type}</TableCell>
              <TableCell>
                {/* a new value from the extension starts the field again */}
                <MappingField key={row.value} row={row} readonly={readonly} onChange={value => onChange(row.key, value)} />
              </TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </Flex>
  );
};

const Detail = ({ label, value }: { label: string; value: string }) => {
  const { t } = useTranslation();
  return (
    <Flex direction='column' gap={1}>
      <span className='text-xs text-n700'>{label}</span>
      <code>{value || t('notSet')}</code>
    </Flex>
  );
};

const RuleTaskMapping = ({ view, onChange }: { view: MappingView; onChange: (key: string, value: string) => void }) => {
  const { t } = useTranslation();
  return (
    <Flex direction='column' gap={3} className='p-3'>
      <Flex direction='column' gap={1}>
        <h2 className='m-0 text-base font-semibold'>{view.name || t('ruleTask')}</h2>
        <span className='text-xs text-n700'>{t('location', { process: view.process, pid: view.pid })}</span>
      </Flex>
      <Flex gap={4} className='flex-wrap'>
        <Detail label={t('decision')} value={view.decision} />
        <Detail label={t('inputObject')} value={view.inputObject} />
        <Detail label={t('outputObject')} value={view.outputObject} />
      </Flex>
      {view.message ? (
        <Message variant='warning' message={viewMessageText(t, view.message)} />
      ) : (
        <>
          <span className='text-xs text-n700'>{view.readonly ? t('readonly') : t('help')}</span>
          <datalist id={FIELDS}>
            {view.fields.map(field => (
              <option key={field} value={field} />
            ))}
          </datalist>
          <Flex gap={4} className='flex-wrap items-start'>
            <MappingTable title={t('inputs')} column={t('inputColumn')} rows={view.inputs} readonly={view.readonly} onChange={onChange} />
            <MappingTable
              title={t('results')}
              column={t('resultColumn')}
              rows={view.results}
              readonly={view.readonly}
              onChange={onChange}
            />
          </Flex>
        </>
      )}
    </Flex>
  );
};

export const RuleMapping = ({ messenger }: { messenger: Messenger }) => {
  const { t } = useTranslation();
  const { state, setMapping } = useViewState(messenger);
  switch (state.kind) {
    case 'noDesigner':
      return <PanelMessage icon={IvyIcons.InfoCircle} message={t('noDesigner')} />;
    case 'noRuleTask':
      return <PanelMessage icon={IvyIcons.Rule} message={t('noRuleTask')} />;
    case 'loading':
      return (
        <Flex alignItems='center' justifyContent='center' className='h-full p-6'>
          <Spinner />
        </Flex>
      );
    case 'error':
      return <PanelMessage icon={IvyIcons.ErrorXMark} message={t('loadError', { message: state.message })} />;
    case 'mapping':
      return <RuleTaskMapping view={state.view} onChange={setMapping} />;
  }
};
