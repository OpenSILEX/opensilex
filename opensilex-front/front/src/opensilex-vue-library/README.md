# opensilex-vue-library

Bibliothèque interne de composants Vue d'OpenSILEX. Ce n'est pas un paquet npm : c'est un simple dossier,
ni buildé ni versionné.

## Utilisation

**Dans opensilex-front** : import direct du composant par son chemin complet, via l'alias `opensilex-vue-library/*`
(déclaré dans `vite.config.ts` et `tsconfig.json`) :

```ts
import OVLButton from "opensilex-vue-library/components/common/OVLButton.vue";
```

**Dans les autres modules** : `index.ts` charge dynamiquement (`import.meta.glob`) tous les `.vue` de `components/`
et `main.ts` du front les enregistre globalement sous le nom `opensilex-library-<NomDuFichier>` :

```html
<opensilex-library-OVLButton :label="t('...')" icon="fa#plus" @click="..." />
```

Tout nouveau composant ajouté dans `components/` est donc exposé automatiquement, sans rien exporter à la main.

## Règles

- **Aucune dépendance vers l'application** : pas d'import `@/…`, pas de `vue-i18n`, de store (`vuex`), de `$opensilex`,
  de service API, ni de composant enregistré globalement par l'app.
- Dépendances autorisées : `vue` et des paquets npm (ex. `@fortawesome/vue-fontawesome`).
- Imports internes à la librairie en chemins **relatifs** uniquement.
- Composants préfixés par `OVL` (OpenSILEX Vue Library), un composant par fichier `.vue`, rangés par thème dans
  les sous-dossiers de `components/` (ex. `components/common/`).
- Noms de fichiers uniques dans `components/` (y compris sous-dossiers) : seul le nom du fichier sert au nom global.
- Les textes (`label`, `helpMessage`, …) sont reçus **déjà traduits** : la traduction est à la charge de l'appelant.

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

Les composants sont documentés dans Storybook. Depuis `opensilex-front/front` :

```bash
npm run storybook        # serveur de dev sur http://localhost:6006
npm run build-storybook  # build statique dans src/opensilex-vue-library/storybook-static
```

- Configuration dans `.storybook/` : `main.ts` (Vite + plugin Vue, sans le `vite.config.ts` de l'app)
  et `preview.ts` (reproduit les prérequis hôte ci-dessus : Bootstrap, Bootstrap Icons, thème, FontAwesome).
- Stories à côté de chaque composant : `components/common/OVLButton.vue` → `components/common/OVLButton.stories.ts`.
- Tout nouveau composant ajouté dans `components/` doit avoir sa story.
