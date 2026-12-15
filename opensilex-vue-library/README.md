# opensilex-vue-library

Internal library of OpenSILEX Vue components, at the root of the repository. It is not a published package: it has its
own `package.json` and its own Vite config, but it is neither versioned nor published on npm, and it is not a Maven module.

This library aims to contain only pure Vue components. A pure component means that this component
- does not depend on any state (store, localstorage, ...) of the application
- does not depend on any external service (even the OpenSILEX API)
- limit usage of external libraries (that is why internationalization is not handled here)

Because of this, every component should have a deterministic behavior. Its behavior and visuals depend on its props but
should not depend on the application state, nor on the API responses.

Every component should be documented using the Storybook.

## Build

**No separate build for the application**: `opensilex-front` consumes the library **sources** through the alias
`opensilex-vue-library` → `opensilex-vue-library/src` (in the front's `vite.config.ts` and `tsconfig.json`). Building the front
(Maven or `npm run build`) therefore also compiles the library components, and hot reload works in dev.

The library's `vite.config.ts` (lib mode, `vue` and `@fortawesome/*` as external) is used only for Storybook and to
check that the library compiles on its own, without the application:

## Usage

**In opensilex-front**: direct import of the component by its full path, through the `opensilex-vue-library/*` alias
(declared in `vite.config.ts` and `tsconfig.json`):

```ts
import OButton from "opensilex-vue-library/components/common/OButton.vue";
```

**In the other modules**: `src/index.ts` dynamically loads (`import.meta.glob`) every `.vue` in `components/`
and the front's `main.ts` registers them globally under the name `opensilex-library-<FileName>`:

```html
<opensilex-library-OButton :label="t('...')" icon="fa#plus" @click="..." />
```

Any new component added to `components/` is therefore exposed automatically, without exporting anything by hand.

### Autocompletion and components.d.ts

The IDE can automatically suggest the library components, thanks to the `components.d.ts` file generated from
`src/index.ts` (via `vue-tsc --declaration`).

This file is versioned and regenerated automatically on every build (via `npm run build` or `npm run storybook`).

## Rules

- **No dependency on the application**: no `@/…` import, no `vue-i18n`, store (`vuex`), `$opensilex`,
  API service, or component registered globally by the app.
- Allowed dependencies: `vue` and npm packages (e.g. `@fortawesome/vue-fontawesome`). Those provided by the host
  application (`vue`, `@fortawesome/*`) are declared as `peerDependencies` (and as `devDependencies` for Storybook);
  the front deduplicates them via `resolve.dedupe` so that there is only one copy.
- Imports internal to the library use **relative** paths only.
- Components prefixed with `O` (OpenSILEX Vue Library).
- File names are unique within `components/` (including subfolders): only the file name is used for the global name.
- Texts (`label`, `helpMessage`, …) are received **already translated**: translation is the caller's responsibility.

## Styles

The `.css` files in the `styles/` folder are imported automatically by `src/index.ts`
(`import.meta.glob('../styles/**/*.css', { eager: true })`): they are therefore included in the front bundle, like the
components, and loaded in Storybook (via `preview.ts`).

The front theme (`opensilex-front/front/theme/`), on the other hand, is compiled and served by the backend, then injected when
the application starts. It is therefore **not** loaded in Storybook.

- **Native CSS only** (CSS nesting allowed): no mixins or SCSS variables from the front.
- The theme CSS variables (`--color-primary`, `--main-color-theme`, …) can be used as they are defined in this library.

## Storybook

Components are documented in Storybook. From `opensilex-vue-library/` (after `npm install`):

```bash
npm run storybook        # dev server on http://localhost:6006
npm run build-storybook  # static build in storybook-static/
```

- Configuration in `.storybook/`: `main.ts` (uses the library's `vite.config.ts`)
  and `preview.ts` (reproduces the host prerequisites above: Bootstrap, Bootstrap Icons, FontAwesome, and laod internal css thanks to `src/index.ts`).
- Stories next to each component: `src/components/common/OButton.vue` → `src/components/common/OButton.stories.ts`.
- Any new component added to `components/` must have its story.
