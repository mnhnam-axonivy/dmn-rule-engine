import { Button, Flex, Message, PanelMessage, Spinner } from '@axonivy/ui-components';
import { IvyIcons } from '@axonivy/ui-icons';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { usePage } from './context/usePage';
import { ObjectPicker } from './ObjectPicker';
import type { PageObject } from './protocol';

const Loading = () => (
  <Flex alignItems='center' justifyContent='center' className='h-screen'>
    <Spinner />
  </Flex>
);

const PageHeader = ({ model }: { model: string }) => {
  const { t } = useTranslation();
  return (
    <Flex direction='column' gap={1}>
      <h2 className='m-0 text-lg font-semibold'>{t('title', { model })}</h2>
      <span className='text-n700'>{t('intro')}</span>
    </Flex>
  );
};

const NoObjects = ({ model, onSkip }: { model: string; onSkip: () => void }) => {
  const { t } = useTranslation();
  return (
    <Flex direction='column' gap={4} className='max-w-3xl p-6'>
      <PageHeader model={model} />
      <Message variant='warning' message={t('noObjects')} />
      <Flex>
        <Button size='large' onClick={onSkip}>
          {t('skip')}
        </Button>
      </Flex>
    </Flex>
  );
};

const hasUsedField = (object?: PageObject) => object?.fields.some(field => field.used) ?? false;

export const DmnRulePage = () => {
  const { t } = useTranslation();
  const [input, setInput] = useState<string>();
  const [output, setOutput] = useState<string>();
  const { data, apply, skip } = usePage();

  if (data.isPending) {
    return <Loading />;
  }
  if (data.isError) {
    return <PanelMessage icon={IvyIcons.ErrorXMark} message={t('error', { error: data.error.message })} />;
  }
  const { model, objects } = data.data;
  if (objects.length === 0) {
    return <NoObjects model={model} onSkip={skip} />;
  }

  const inputObject = objects.find(object => object.path === input);
  const outputObject = objects.find(object => object.path === output);
  const create = () => {
    if (input && output) {
      apply.mutate({ input, output });
    }
  };

  return (
    <Flex direction='column' gap={4} className='max-w-3xl p-6'>
      <PageHeader model={model} />
      <ObjectPicker title={t('input')} help={t('inputHelp')} objects={objects} value={input} onChange={setInput} />
      <ObjectPicker title={t('output')} help={t('outputHelp')} objects={objects} value={output} onChange={setOutput} />
      {apply.isError && <Message variant='error' message={apply.error.message} />}
      <Flex gap={2}>
        <Button
          variant='primary'
          size='large'
          disabled={apply.isPending || !hasUsedField(inputObject) || !hasUsedField(outputObject)}
          icon={apply.isPending ? IvyIcons.Spinner : IvyIcons.Plus}
          spin={apply.isPending}
          onClick={create}
        >
          {t('create')}
        </Button>
        <Button size='large' onClick={skip}>
          {t('skip')}
        </Button>
      </Flex>
    </Flex>
  );
};
