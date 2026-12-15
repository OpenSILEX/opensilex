---
title: "Report, deref and incubator features must not modify the shared core front; customize inside the module instead"
author: Valentin
date: 2026-12-15
branch: feature/valentin/sem3
cost: { minutes: 12, tokens: 116621 }
id: l-7c4c16fc
scope: repo
status: active
src: agent
touches:
  - opensilex-report/front/src/components/report/ReportTypeSelector.vue
  - opensilex-front/front/src/components/common/forms/TypeForm.vue
  - opensilex-front/front/src/main.ts
---

## Decided
Work on the report, deref or incubator modules stays inside those modules. The shared core front (opensilex-front) is not changed for them, not even to add a small backward-compatible hook such as a slot on a shared component. When a shared component is missing an extension point, build a small local equivalent in the module.

## Tried and ruled out
Adding an `option-label` slot to the shared TypeForm, so the report template page could mark the types that have a template. Rejected because it touches core front. Replaced by a local selector in opensilex-report that reuses globally available pieces.

## Watch out
- A local copy of a shared component's logic won't follow future changes to the original. Keep the copy minimal.
- Building the report front: global yarn 4 refuses the module (missing from lockfile), and the old webpack breaks on recent Node (ERR_OSSL_EVP_UNSUPPORTED).

In the code:
- local selector: opensilex-report/front/src/components/report/ReportTypeSelector.vue (copy of opensilex-front/front/src/components/common/forms/TypeForm.vue loading logic)
- globally available: `treeselect` (registered in opensilex-front/front/src/main.ts), `$opensilex.getService("opensilex.OntologyService").getSubClassesOf`, `$opensilex.buildTreeListOptions`, `opensilex-FormField`
- build: `cd opensilex-report/front && NODE_OPTIONS=--openssl-legacy-provider ./node_modules/.bin/vue-cli-service build --target lib --formats commonjs,umd-min src/index.ts --mode production`
