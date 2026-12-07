import {
  Button,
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
import type { MappingRow, MappingView, Problem } from './protocol';
import { useViewState } from './useViewState';

const FIELDS = 'rule-mapping-fields';

type SetMappings = (values: Record<string, string>) => void;

const problemText = (t: TFunction, { code, params }: Problem) => {
  switch (code) {
    case 'notMapped':
      return t('problemNotMapped');
    case 'notAField':
      return t('problemNotAField', params);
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

/**
 * The mapping of a row: saved when the field is left or Enter is pressed; Enter in an empty field takes the suggestion,
 * Escape restores the field.
 */
const MappingField = ({
  row,
  result,
  readonly,
  onChange
}: {
  row: MappingRow;
  result: boolean;
  readonly: boolean;
  onChange: (value: string) => void;
}) => {
  const { t } = useTranslation();
  const [value, setValue] = useState(row.value);
  const commit = (next: string) => {
    if (next.trim() !== row.value) {
      onChange(next.trim());
    }
  };
  const empty = result ? t('placeholderNotWritten') : t('placeholderNotMapped');
  return (
    <Flex direction='column' gap={1}>
      <Input
        value={value}
        list={FIELDS}
        disabled={readonly}
        placeholder={row.suggestion ? t('placeholderSuggestion', { field: row.suggestion, empty }) : empty}
        aria-label={row.name}
        onChange={event => setValue(event.target.value)}
        onBlur={() => commit(value)}
        onKeyDown={event => {
          if (event.key === 'Enter') {
            const next = value.trim() || row.suggestion;
            setValue(next);
            commit(next);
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
  result,
  readonly,
  onChange
}: {
  title: string;
  column: string;
  rows: MappingRow[];
  result: boolean;
  readonly: boolean;
  onChange: SetMappings;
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
                <MappingField
                  key={row.value}
                  row={row}
                  result={result}
                  readonly={readonly}
                  onChange={value => onChange({ [row.key]: value })}
                />
              </TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </Flex>
  );
};

const RuleTaskMapping = ({ view, onChange }: { view: MappingView; onChange: SetMappings }) => {
  const { t } = useTranslation();
  const suggested = Object.fromEntries(
    [...view.inputs, ...view.results].filter(row => !row.value && row.suggestion).map(row => [row.key, row.suggestion])
  );
  return (
    <Flex direction='column' gap={3} className='p-3'>
      <Flex direction='column' gap={1}>
        <h2 className='m-0 text-base font-semibold'>{view.name || t('ruleTask')}</h2>
        <span className='text-xs text-n700'>{t('location', { process: view.process, pid: view.pid })}</span>
      </Flex>
      <Flex direction='column' gap={1}>
        <span className='text-xs text-n700'>{t('decision')}</span>
        <code>{view.decision || t('notSet')}</code>
      </Flex>
      {view.message ? (
        <Message variant='warning' message={viewMessageText(t, view.message)} />
      ) : (
        <>
          <Flex alignItems='center' justifyContent='space-between' gap={2} className='flex-wrap'>
            <span className='text-xs text-n700'>{view.readonly ? t('readonly') : t('help')}</span>
            <Button
              icon={IvyIcons.Rule}
              disabled={view.readonly || Object.keys(suggested).length === 0}
              onClick={() => onChange(suggested)}
            >
              {t('mapSuggested')}
            </Button>
          </Flex>
          <datalist id={FIELDS}>
            {view.fields.map(field => (
              <option key={field} value={field} />
            ))}
          </datalist>
          <Flex gap={4} className='flex-wrap items-start'>
            <MappingTable
              title={t('inputs')}
              column={t('inputColumn')}
              rows={view.inputs}
              result={false}
              readonly={view.readonly}
              onChange={onChange}
            />
            <MappingTable
              title={t('results')}
              column={t('resultColumn')}
              rows={view.results}
              result={true}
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
  const { state, setMappings } = useViewState(messenger);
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
      return <RuleTaskMapping view={state.view} onChange={setMappings} />;
  }
};
