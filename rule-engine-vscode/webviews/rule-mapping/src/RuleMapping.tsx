import {
  Badge,
  Flex,
  Input,
  Message,
  PanelMessage,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow
} from '@axonivy/ui-components';
import { IvyIcons } from '@axonivy/ui-icons';
import { useTranslation } from 'react-i18next';
import type { Messenger } from 'vscode-messenger-webview';
import type { RuleTask } from './protocol';
import { useViewState } from './useViewState';

/** A row of the mock: an input or a result of the decision and the process data it maps to. */
type MockRow = { name: string; type: string; field: string };

// examples until the rows come from the model of the decision
const mockInputs = (object = 'in'): MockRow[] => [
  { name: 'age', type: 'number', field: `${object}.age` },
  { name: 'membership', type: 'string', field: `${object}.membership` }
];
const mockResults = (object = 'in'): MockRow[] => [{ name: 'discount', type: 'number', field: `${object}.discount` }];

const Detail = ({ label, value }: { label: string; value?: string }) => {
  const { t } = useTranslation();
  return (
    <Flex direction='column' gap={1}>
      <span className='text-xs text-n700'>{label}</span>
      <code>{value ?? t('notSet')}</code>
    </Flex>
  );
};

const MappingTable = ({ title, column, rows }: { title: string; column: string; rows: MockRow[] }) => {
  const { t } = useTranslation();
  return (
    <Flex direction='column' gap={1} className='min-w-72 flex-1'>
      <h3 className='m-0 text-sm font-semibold'>{title}</h3>
      <Table>
        <TableHeader>
          <TableRow>
            <TableHead>{column}</TableHead>
            <TableHead>{t('type')}</TableHead>
            <TableHead>{t('processData')}</TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {rows.map(row => (
            <TableRow key={row.name}>
              <TableCell>{row.name}</TableCell>
              <TableCell className='text-n700'>{row.type}</TableCell>
              <TableCell>
                <Input value={row.field} readOnly aria-label={row.name} />
              </TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </Flex>
  );
};

const RuleTaskMapping = ({ process, task }: { process: string; task: RuleTask }) => {
  const { t } = useTranslation();
  return (
    <Flex direction='column' gap={3} className='p-3'>
      <Flex direction='column' gap={1}>
        <Flex alignItems='center' gap={2}>
          <h2 className='m-0 text-base font-semibold'>{task.name || t('ruleTask')}</h2>
          <Badge variant='orange'>{t('mock')}</Badge>
        </Flex>
        <span className='text-xs text-n700'>{t('location', { process, pid: task.pid })}</span>
      </Flex>
      <Flex gap={4} className='flex-wrap'>
        <Detail label={t('decision')} value={task.decision} />
        <Detail label={t('inputObject')} value={task.inputObject} />
        <Detail label={t('outputObject')} value={task.outputObject} />
      </Flex>
      <Message variant='info' message={t('mockInfo')} />
      <Flex gap={4} className='flex-wrap'>
        <MappingTable title={t('inputs')} column={t('inputColumn')} rows={mockInputs(task.inputObject)} />
        <MappingTable title={t('results')} column={t('resultColumn')} rows={mockResults(task.outputObject)} />
      </Flex>
    </Flex>
  );
};

export const RuleMapping = ({ messenger }: { messenger: Messenger }) => {
  const { t } = useTranslation();
  const state = useViewState(messenger);
  switch (state.kind) {
    case 'noDesigner':
      return <PanelMessage icon={IvyIcons.InfoCircle} message={t('noDesigner')} />;
    case 'noRuleTask':
      return <PanelMessage icon={IvyIcons.Rule} message={t('noRuleTask')} />;
    case 'ruleTask':
      return <RuleTaskMapping process={state.process} task={state.task} />;
  }
};
