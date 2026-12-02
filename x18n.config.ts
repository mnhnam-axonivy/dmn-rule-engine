import { defineConfig } from '@x18n/cli';

export default defineConfig({
  sourceLocale: 'en',
  resources: [{ pattern: 'extension/package.nls.{locale}.{ext}' }, { pattern: 'extension/package.nls.{ext}' }]
});
