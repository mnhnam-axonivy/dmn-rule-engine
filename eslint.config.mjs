import config from '@axonivy/eslint-config';

export default config.defineConfig(
  ...config.base,
  ...config.i18n,
  ...config.tailwind('webview/src/index.css', import.meta.dirname),
  {
    name: 'typescript-eslint',
    languageOptions: {
      parserOptions: {
        project: true,
        tsconfigRootDir: import.meta.dirname
      }
    }
  },
  {
    name: 'ignore-files',
    ignores: ['**/dist/**', 'x18n.config.ts']
  }
);
