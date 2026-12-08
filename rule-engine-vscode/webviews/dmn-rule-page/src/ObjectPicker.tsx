import { BasicCombobox, cn, Flex, Label, Message, type BasicComboboxItem } from '@axonivy/ui-components';
import { useMemo } from 'react';
import { useTranslation } from 'react-i18next';
import type { PageObject } from './protocol';

const MAX_RESULTS = 50;

type ObjectItem = BasicComboboxItem & { object: PageObject };

const objectItem = (object: PageObject): ObjectItem => ({
  value: object.path,
  label: object.path,
  object
});

const matchesQuery = ({ object }: ObjectItem, query: string) => {
  const text = `${object.path} ${object.dataClass} ${object.namespace}`.toLowerCase();
  return query
    .toLowerCase()
    .split(' ')
    .every(word => text.includes(word));
};

type ObjectPickerProps = {
  title: string;
  help: string;
  objects: PageObject[];
  /** the path of the chosen object, e.g. in.invoice */
  value?: string;
  onChange: (value?: string) => void;
};

export const ObjectPicker = ({ title, help, objects, value, onChange }: ObjectPickerProps) => {
  const { t } = useTranslation();
  const items = useMemo(() => objects.map(objectItem), [objects]);
  const chosen = items.find(item => item.value === value) ?? null;
  return (
    <Flex direction='column' gap={2}>
      <Flex direction='column' gap={1}>
        <Label>{title}</Label>
        <span className='text-xs text-n700'>{help}</span>
      </Flex>
      <BasicCombobox<ObjectItem>
        items={items}
        value={chosen}
        onValueChange={item => onChange(item?.value)}
        filter={matchesQuery}
        limit={MAX_RESULTS}
        autoHighlight
        placeholder={t('searchPlaceholder')}
        emptyLabel={t('noObjectFound')}
        itemRenderer={({ object }) => (
          <Flex alignItems='center' gap={2} className='w-full min-w-0'>
            <span className='truncate'>{object.path}</span>
            <span className='ml-auto truncate text-n700'>{object.dataClass}</span>
          </Flex>
        )}
      />
      {chosen && <Fields object={chosen.object} />}
    </Flex>
  );
};

/** The fields of the data class of the object that become columns of the decision table; one of another type is left out. */
const Fields = ({ object }: { object: PageObject }) => {
  const { t } = useTranslation();
  if (!object.fields.some(field => field.used)) {
    return <Message variant='warning' message={t('noSupportedField', { dataClass: object.dataClass })} />;
  }
  return (
    <ul className='m-0 flex list-none flex-col gap-1 p-0 text-xs'>
      {object.fields.map(field => (
        <li key={field.name} className={cn('flex gap-2', !field.used && 'opacity-50')}>
          <span>{field.name}</span>
          <span className='text-n700'>{field.type}</span>
          {!field.used && <span className='text-n700'>{t('leftOut')}</span>}
        </li>
      ))}
    </ul>
  );
};
