// Build used by Netlify (see netlify.toml). The site is on Netlify, the API runs on your Oracle VM behind HTTPS,
// so the browser calls the API directly. Put YOUR API address here (no trailing slash, keep the /api at the end),
// and add the Netlify site address to PFY_CORS_ORIGINS in pfy-be-hub/.env on the VM.
export const environment = {
  apiUrl: 'https://pfy-api.onrender.com/api',
};
