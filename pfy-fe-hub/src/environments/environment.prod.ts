// Production build: same-origin. Serve the app and route /api to the backend with a reverse proxy
// (nginx, ALB...). Change this if the API lives on another domain (and add that origin to PFY_CORS_ORIGINS).
export const environment = {
  apiUrl: '/api',
};
