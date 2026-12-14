# Developer console (frontend)

The web interface used for **local development**. It includes extra showcase
pages and demo content, and is the variant served by default. Use it together
with the backend developer console.

## How to start

From the `frontend` folder (after `npm install`, and with a backend running):

```bash
npm start
```

Then open <http://localhost:4200>.

## Plugin packages from npm

A published plugin package can be wired into the local dev build through
`src/app/app-plugins.ts`. It imports the `@valtimo/*` libraries as bare
specifiers, which do not resolve from inside `node_modules` against the
workspace links. So `npm install` (its `postinstall` step,
`scripts/copy-dev-plugin-packages.js`) copies each package listed in that script
to `frontend/dev-plugin-packages/`, and `tsconfig.json` maps it there. If
`npm start` reports `Could not resolve "@valtimo/plugin"` (or another
`@valtimo/*` library) inside `node_modules/<package>`, that copy is missing: run
`npm run postinstall` once.

No package is wired in at the moment. `@epistola.app/valtimo-plugin` was, but
it is built on Form.io 4 (`formiojs`) and Valtimo 13; it returns once a
release supports Form.io 5 and Valtimo 14. The backend Epistola plugin and the
Epistola Suite in the dev docker stack are unchanged.
