/**
 * Backend base URL. Override with VITE_API_BASE_URL in .env.local
 * (see .env.example). API paths in src/api already include the /api
 * prefix, so this is just scheme + host + port, no trailing slash.
 */
export const API_BASE_URL: string = (
  import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080'
).replace(/\/$/, '')
