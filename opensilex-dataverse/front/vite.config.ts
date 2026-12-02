import { defineConfig } from 'vite';
import vue from '@vitejs/plugin-vue';
import { resolve } from 'node:path';

const frontSource = resolve(import.meta.dirname, '../../opensilex-front/front/src');
const moduleSource = resolve(import.meta.dirname, 'src');

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: [
      { find: '@dataverse', replacement: moduleSource },
      { find: '@', replacement: frontSource },
      { find: 'opensilex-core', replacement: resolve(import.meta.dirname, '../../opensilex-core/front/src') },
      { find: 'opensilex-security', replacement: resolve(import.meta.dirname, '../../opensilex-security/front/src') }
    ]
  },
  build: {
    outDir: 'dist',
    minify: true,
    lib: {
      entry: resolve(moduleSource, 'index.ts'),
      name: 'opensilex-dataverse',
      fileName: (format) => `opensilex-dataverse.${format}.min.js`,
      formats: ['umd']
    },
    rolldownOptions: {
      external: ['vue', 'vue-i18n', 'vue-router', 'naive-ui'],
      output: {
        globals: {
          vue: 'Vue',
          'vue-i18n': 'VueI18n',
          'vue-router': 'VueRouter',
          'naive-ui': 'NaiveUI'
        }
      }
    }
  },
  base: '/lib/'
});
