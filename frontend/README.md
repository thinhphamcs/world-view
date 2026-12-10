# world-view frontend

Angular 21 client for the world-view news API. Setup, commands and project layout are in the [main README](../README.md); npm commands in the [cheatsheet](../docs/cheatsheet.md#npm-frontend); why it's built this way in [decisions 10–12](../docs/decisions.md#10-frontend-reaches-the-api-through-cors-not-a-dev-proxy).

```bash
npm ci                      # install (exact lockfile versions, no install scripts)
npm start                   # http://localhost:4200 (needs the backend on :8080)
npm test -- --watch=false   # Vitest, run once
```
