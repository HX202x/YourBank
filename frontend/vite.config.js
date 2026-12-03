import { defineConfig } from 'vite';

export default defineConfig({
  server: {
    proxy: { '/api': 'http://localhost:8080', '/swagger-ui': 'http://localhost:8080',
      '/v3/api-docs': 'http://localhost:8080' }
  }
});
