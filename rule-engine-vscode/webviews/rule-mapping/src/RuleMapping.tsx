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
  TableRow,
  Tabs,
  TabsContent,
  TabsList,
  TabsTrigger
} from '@axonivy/ui-components';
import { IvyIcons } from '@axonivy/ui-icons';
import type { TFunction } from 'i18next';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import type { Messenger } from 'vscode-messenger-webview';
import type { Fallback, MappingChange, MappingRow, MappingView, Problem, RuleTab } from './protocol';
import { useViewState } from './useViewState';

const FIELDS = 'rule-mapping-fields';

/** The field the row is mapped to, found by name; empty if there is none. */
const mappedField = (fallback: Fallback) =>
  fallback.kind === 'field' || fallback.kind === 'itself' || fallback.kind === 'whole' || fallback.kind === 'entries'
    ? fallback.target
    : '';

/** What an empty field means, or how the field was found if not by the name of the row. */
const fieldHint = (t: TFunction, fallback: Fallback) => {
  switch (fallback.kind) {
    case 'itself':
      return t('hintItself');
    case 'whole':
      return t('hintWhole');
    case 'entries':
      return t('hintEntries');
    case 'calculation':
      return t('hintCalculation', { target: fallback.target });
    case 'notWritten':
      return t('hintNotWritten');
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
      return t('problemWrongType', params);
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

/** The object of the inputs or of the results: saved when the field is left or Enter is pressed; Escape restores it. */
const ObjectField = ({
  label,
  help,
  value: saved,
  readonly,
  onChange
}: {
  label: string;
  help: string;
  value: string;
  readonly: boolean;
  onChange: (value: string) => void;
}) => {
  const [value, setValue] = useState(saved);
  const commit = () => {
    if (value.trim() !== saved) {
      onChange(value.trim());
    }
  };
  return (
    <Flex direction='column' gap={1} className='min-w-72 flex-1'>
      <span className='text-xs font-semibold'>{label}</span>
      <Input
        value={value}
        list={FIELDS}
        disabled={readonly}
        placeholder={help}
        aria-label={label}
        onChange={event => setValue(event.target.value)}
        onBlur={commit}
        onKeyDown={event => {
          if (event.key === 'Enter') {
            commit();
          } else if (event.key === 'Escape') {
            setValue(saved);
          }
        }}
      />
    </Flex>
  );
};

/** The inputs or the results: where each comes from or goes, read only. */
const MappingTable = ({ title, column, target, rows }: { title: string; column: string; target: string; rows: MappingRow[] }) => {
  const { t } = useTranslation();
  return (
    <Flex direction='column' gap={1} className='min-w-80 flex-1'>
      <h3 className='m-0 text-sm font-semibold'>{title}</h3>
      <Table>
        <TableHeader>
          <TableRow>
            <TableHead>{column}</TableHead>
            <TableHead>{t('type')}</TableHead>
            <TableHead className='w-1/2'>{target}</TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {rows.map(row => (
            <TableRow key={row.key}>
              <TableCell className='align-top'>{row.name}</TableCell>
              <TableCell className='align-top text-n700'>{row.type}</TableCell>
              <TableCell>
                <Flex direction='column' gap={1}>
                  {/* read only: the field is found by name, its type is checked */}
                  <Input
                    value={mappedField(row.fallback)}
                    readOnly
                    placeholder={fieldHint(t, row.fallback)}
                    title={fieldHint(t, row.fallback)}
                    aria-label={row.name}
                    aria-invalid={row.problems.some(problem => problem.severity === 'error')}
                  />
                  {row.problems.map(problem => (
                    <Message
                      key={`${problem.code} ${JSON.stringify(problem.params)}`}
                      variant={problem.severity}
                      message={problemText(t, problem)}
                    />
                  ))}
                </Flex>
              </TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </Flex>
  );
};

const RuleTaskMapping = ({ view, onChange }: { view: MappingView; onChange: (change: MappingChange) => void }) => {
  const { t } = useTranslation();
  return (
    <Flex direction='column' gap={3} className='p-3'>
      <Flex direction='column' gap={1}>
        <h2 className='m-0 text-base font-semibold'>{t('ruleTitle', { name: view.name })}</h2>
        <span className='text-xs text-n700'>{t('location', { process: view.process, pid: view.pid })}</span>
      </Flex>
      <Flex direction='column' gap={1}>
        <span className='text-xs text-n700'>{t('decision')}</span>
        <code>{view.decision || t('notSet')}</code>
      </Flex>
      <datalist id={FIELDS}>
        {view.fields.map(field => (
          <option key={field} value={field} />
        ))}
      </datalist>
      {/* a new value from the extension starts the fields again */}
      <Flex gap={4} className='flex-wrap' key={`${view.inputObject}|${view.outputObject}`}>
        <ObjectField
          label={t('inputObject')}
          help={t('inputObjectHelp')}
          value={view.inputObject}
          readonly={view.readonly}
          onChange={value => onChange({ key: 'input', value })}
        />
        <ObjectField
          label={t('outputObject')}
          help={t('outputObjectHelp')}
          value={view.outputObject}
          readonly={view.readonly}
          onChange={value => onChange({ key: 'output', value })}
        />
      </Flex>
      <span className='text-xs text-n700'>{view.readonly ? t('readonly') : t('help')}</span>
      {view.message ? (
        <Message variant='warning' message={viewMessageText(t, view.message)} />
      ) : (
        <Flex gap={4} className='flex-wrap items-start'>
          <MappingTable title={t('inputs')} column={t('inputColumn')} target={t('comesFrom')} rows={view.inputs} />
          <MappingTable title={t('results')} column={t('resultColumn')} target={t('goesTo')} rows={view.results} />
        </Flex>
      )}
    </Flex>
  );
};

/** A tab for each DMN Rule of the process. */
const RuleTabs = ({
  rules,
  view,
  onSelect,
  onChange
}: {
  rules: RuleTab[];
  view: MappingView;
  onSelect: (pid: string) => void;
  onChange: (change: MappingChange) => void;
}) => (
  <Tabs value={view.pid} onValueChange={onSelect}>
    <TabsList>
      {rules.map(rule => (
        <TabsTrigger key={rule.pid} value={rule.pid}>
          {rule.name}
        </TabsTrigger>
      ))}
    </TabsList>
    <TabsContent value={view.pid}>
      <RuleTaskMapping view={view} onChange={onChange} />
    </TabsContent>
  </Tabs>
);

export const RuleMapping = ({ messenger }: { messenger: Messenger }) => {
  const { t } = useTranslation();
  const { state, setObject, selectRule } = useViewState(messenger);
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
      return <RuleTabs rules={state.rules} view={state.view} onSelect={selectRule} onChange={setObject} />;
  }
};
