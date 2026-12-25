import path from 'path';
import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';

export default defineConfig(({ mode }) => {
  // Đọc INTERNAL_SERVICE_TOKEN từ file .env ở thư mục gốc dự án (chỉ chạy ở Node.js, không lộ ra FE)
  const rootEnv = loadEnv(mode, path.resolve(__dirname, '..'), '');

  return {
    plugins: [react(), tailwindcss()],
    resolve: {
      alias: {
        '@': path.resolve(__dirname, './src'),
      },
    },
    server: {
      proxy: {
        '/api': {
          target: 'http://127.0.0.1:8081',
          changeOrigin: true,
          headers: {
            'X-Internal-Token': rootEnv.INTERNAL_SERVICE_TOKEN || '',
          },
        },
      },
    },
  };
});
