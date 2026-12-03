import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

// the extension loads index.js and index.css by these names, see extension/src/page/webview-html.ts
export default defineConfig({
  plugins: [tailwindcss(), react()],
  base: './',
  build: {
    outDir: '../extension/dist/webview',
    emptyOutDir: true,
    cssCodeSplit: false,
    chunkSizeWarningLimit: 5000,
    rollupOptions: {
      output: {
        entryFileNames: 'index.js',
        chunkFileNames: '[name].js',
        assetFileNames: asset => (asset.names.some(name => name.endsWith('.css')) ? 'index.css' : '[name][extname]')
      }
    }
  }
});
