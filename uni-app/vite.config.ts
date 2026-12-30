import { defineConfig } from 'vite'
import uni from '@dcloudio/vite-plugin-uni'

// H5 dev server runs on 5174 (the web admin uses 5173). The backend CORS
// config allows http://localhost:* / http://127.0.0.1:* for /api/**, so the
// client calls the API directly via VITE_API_BASE_URL (see src/config.ts)
// instead of going through a dev proxy — the same code path then works for
// mp-weixin / App builds where no proxy exists.
export default defineConfig({
  plugins: [uni()],
  server: {
    host: true,
    port: 5174,
  },
})
