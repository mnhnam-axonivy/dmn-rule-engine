import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import deTranslation from './translation/rule-mapping/de.json';
import enTranslation from './translation/rule-mapping/en.json';
import jaTranslation from './translation/rule-mapping/ja.json';

/** The language of VS Code, as the extension writes it into the page. */
const vscodeLanguage = () => {
  const language = document.documentElement.lang.toLowerCase().split(/[-_]/)[0];
  return language === 'de' || language === 'ja' ? language : 'en';
};

export const initTranslation = () => {
  if (i18n.isInitializing || i18n.isInitialized) return;
  i18n.use(initReactI18next).init({
    debug: false,
    lng: vscodeLanguage(),
    supportedLngs: ['de', 'en', 'ja'],
    fallbackLng: 'en',
    ns: ['rule-mapping'],
    defaultNS: 'rule-mapping',
    resources: {
      de: { 'rule-mapping': deTranslation },
      en: { 'rule-mapping': enTranslation },
      ja: { 'rule-mapping': jaTranslation }
    }
  });
};
