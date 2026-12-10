# Contributing

Thanks for looking at PosterForYou. Changes come in as pull requests; only the owner merges.

1. **Fork** this repository and create a branch for your change.
2. Run the checks before you push:
   - backend: `cd pfy-be-hub && mvn test` (uses an in-memory database, no keys needed)
   - frontend: `cd pfy-fe-hub && npm ci && npx ng build --configuration production`
3. Open a **pull request** against `main` and say what changed and why. The same checks run on GitHub (CI).
4. The owner reviews it and merges it, or asks for changes.

Please do not put secrets in a pull request (`.env` files, API keys, passwords). Setup instructions are in [README.md](README.md).
