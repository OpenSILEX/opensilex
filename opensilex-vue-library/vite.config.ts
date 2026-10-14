import { defineConfig } from 'vite';
import vue from '@vitejs/plugin-vue';
import { resolve } from 'path';

// Build de vérification : opensilex-front consomme les sources (alias vers src/),
// ce build sert seulement à s'assurer que la librairie compile seule, sans l'application.
export default defineConfig({
  plugins: [vue()],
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
