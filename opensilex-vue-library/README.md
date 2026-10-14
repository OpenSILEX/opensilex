# opensilex-vue-library

Bibliothèque interne de composants Vue d'OpenSILEX, à la racine du dépôt. Ce n'est pas un paquet publié : elle a son
propre `package.json` et sa propre config Vite, mais elle n'est ni versionnée ni publiée sur npm, et ce n'est pas un module Maven.

```
opensilex-vue-library/
├── package.json, vite.config.ts, tsconfig.json
├── .storybook/                      config Storybook
├── styles/                          feuilles de style CSS (importées automatiquement)
└── src/
    ├── index.ts                     enregistrement global (opensilex-library-*)
    └── components/<thème>/          composants + leurs stories (ex. components/common/)
```

## Build

**Pas de build séparé pour l'application** : `opensilex-front` consomme les **sources** de la librairie via l'alias
`opensilex-vue-library` → `opensilex-vue-library/src` (dans `vite.config.ts` et `tsconfig.json` du front). Builder le front
(Maven ou `npm run build`) compile donc aussi les composants de la librairie, et le hot reload fonctionne en dev.

Le `vite.config.ts` de la librairie (lib mode, `vue` et `@fortawesome/*` en external) sert uniquement à Storybook et à
vérifier que la librairie compile seule, sans l'application :

```bash
cd opensilex-vue-library
npm install
npm run build   # → dist/ (ignoré par git, non utilisé par le front)
```

## Utilisation

**Dans opensilex-front** : import direct du composant par son chemin complet, via l'alias `opensilex-vue-library/*`
(déclaré dans `vite.config.ts` et `tsconfig.json`) :

```ts
import OVLButton from "opensilex-vue-library/components/common/OVLButton.vue";
```

**Dans les autres modules** : `src/index.ts` charge dynamiquement (`import.meta.glob`) tous les `.vue` de `components/`
et `main.ts` du front les enregistre globalement sous le nom `opensilex-library-<NomDuFichier>` :

```html
<opensilex-library-OVLButton :label="t('...')" icon="fa#plus" @click="..." />
```

Tout nouveau composant ajouté dans `components/` est donc exposé automatiquement, sans rien exporter à la main.

## Règles

- **Aucune dépendance vers l'application** : pas d'import `@/…`, pas de `vue-i18n`, de store (`vuex`), de `$opensilex`,
  de service API, ni de composant enregistré globalement par l'app.
- Dépendances autorisées : `vue` et des paquets npm (ex. `@fortawesome/vue-fontawesome`). Ceux fournis par l'application
  hôte (`vue`, `@fortawesome/*`) sont déclarés en `peerDependencies` (et en `devDependencies` pour Storybook) ;
  le front les dédoublonne via `resolve.dedupe` pour n'en avoir qu'une copie.
- Imports internes à la librairie en chemins **relatifs** uniquement.
- Composants préfixés par `OVL` (OpenSILEX Vue Library), un composant par fichier `.vue`, rangés par thème dans
  les sous-dossiers de `components/` (ex. `components/common/`).
- Noms de fichiers uniques dans `components/` (y compris sous-dossiers) : seul le nom du fichier sert au nom global.
- Les textes (`label`, `helpMessage`, …) sont reçus **déjà traduits** : la traduction est à la charge de l'appelant.

## Styles

Les fichiers `.css` du dossier `styles/` sont importés automatiquement par `src/index.ts`
(`import.meta.glob('../styles/**/*.css', { eager: true })`) : ils sont donc intégrés au bundle du front, comme les
composants, et chargés dans Storybook (via `preview.ts`).

- **CSS natif uniquement** (imbrication CSS autorisée) : pas de mixins ni de variables SCSS du front.
  Attention, l'imbrication native ne concatène pas : `&-primary` ne produit pas `.btn-primary`, il faut écrire le sélecteur complet.
- Les variables CSS du thème (`--color-primary`, `--main-color-theme`, …) peuvent être utilisées.
- Le thème chargé à l'exécution (`/vuejs/theme/.../style.css`) est chargé après le bundle : il peut surcharger ces styles.

## Prérequis côté application hôte

- CSS Bootstrap 5 et `bootstrap-icons/font/bootstrap-icons.css` chargés.
- Icônes FontAwesome ajoutées à la librairie FA (`library.add(fas)` dans `main.ts`) pour les icônes `fa#…`.
- Variables CSS et classes du thème (`.btn`, `--color-*`, …) pour l'apparence des boutons.

## Composants

| Composant   | Description |
|-------------|-------------|
| `OVLButton` | Bouton Bootstrap avec icône optionnelle (`fa#…` ou `bi-…`), slot `icon`, émet `click`. |
| `OVLIcon`   | Icône FontAwesome (`fa#name`) ou Bootstrap Icons (`bi#bi-name`). |

## Storybook

Les composants sont documentés dans Storybook. Depuis `opensilex-vue-library/` (après `npm install`) :

```bash
npm run storybook        # serveur de dev sur http://localhost:6006
npm run build-storybook  # build statique dans storybook-static/
```

- Configuration dans `.storybook/` : `main.ts` (utilise le `vite.config.ts` de la librairie)
  et `preview.ts` (reproduit les prérequis hôte ci-dessus : Bootstrap, Bootstrap Icons, FontAwesome, et le thème
  `opensilex-front/front/theme/opensilex`, importé pour l'affichage uniquement).
- Stories à côté de chaque composant : `src/components/common/OVLButton.vue` → `src/components/common/OVLButton.stories.ts`.
- Tout nouveau composant ajouté dans `components/` doit avoir sa story.
