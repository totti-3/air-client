import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// base './' keeps every asset path relative, so the build works on GitHub Pages
// under /<repo>/ as well as on a custom domain.
export default defineConfig({
  base: './',
  plugins: [react()],
});
