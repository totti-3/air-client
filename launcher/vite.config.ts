import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import path from 'node:path';

export default defineConfig({
  root: path.resolve(__dirname, 'ui'),
  base: './',
  plugins: [react()],
  resolve: { alias: { '@shared': path.resolve(__dirname, '../shared') } },
  server: { fs: { allow: [path.resolve(__dirname, '..')] } },
  build: { outDir: path.resolve(__dirname, 'dist/ui'), emptyOutDir: true },
});
