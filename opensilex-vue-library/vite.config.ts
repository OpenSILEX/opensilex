import { defineConfig } from 'vite';
import vue from '@vitejs/plugin-vue';
import Components from 'unplugin-vue-components/vite';
import { resolve } from 'path';

// The build will not provide anything useful as the library should be built with opensilex-front. Can be used for debugging.
export default defineConfig({
  plugins: [
    vue(),
    // Generate components.d.ts (GlobalComponents) that is used by the IDE to auto complete component usages.
    Components({
      dirs: [resolve(import.meta.dirname, 'src/components')],
      deep: true,
      dts: resolve(import.meta.dirname, 'components.d.ts'),
    }),
  ],
  build: {
    outDir: 'dist',
    lib: {
      entry: resolve(import.meta.dirname, 'src/index.ts'),
      name: 'opensilex-vue-library',
      fileName: (format) => `opensilex-vue-library.${format}.js`,
      formats: ['es'],
    },
    rolldownOptions: {
      external: ['vue', /^@fortawesome\//],
    },
  },
});
