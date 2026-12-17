import js from "@eslint/js";
import globals from "globals";
import tseslint from "typescript-eslint";
import pluginVue from "eslint-plugin-vue";
import prettier from "eslint-config-prettier/flat";
import { defineConfig } from "eslint/config";

const SOURCE_FILES = ["**/*.{js,mjs,cjs,ts,mts,cts,vue}"];

export default defineConfig([
  // ---------------------------------------------------------------------------
  // Ignored paths: generated or build output (never edited by hand)
  // ---------------------------------------------------------------------------
  {
    ignores: [
      "**/node_modules/**",
      "**/dist/**",
      "**/target/**",
      "**/front/src/lib/**", // TS client generated from the swagger
      "**/front/types/**", // generated types
    ],
  },

  // ---------------------------------------------------------------------------
  // Base presets
  // ---------------------------------------------------------------------------
  {
    files: SOURCE_FILES,
    plugins: { js },
    extends: ["js/recommended"],
    languageOptions: { globals: globals.browser },
  },
  tseslint.configs.recommended,
  {
    files: SOURCE_FILES,
    extends: [pluginVue.configs["flat/essential"]],
  },
  {
    // Parse <script lang="ts"> blocks of .vue files with the TypeScript parser
    files: ["**/*.vue"],
    languageOptions: { parserOptions: { parser: tseslint.parser } },
  },
  {
    // Node-side files (config, scripts) need Node globals
    files: ["eslint.config.js", "scripts/**", "**/*.{cjs,mjs}"],
    languageOptions: { globals: globals.node },
  },

  // ---------------------------------------------------------------------------
  // OpenSILEX team rules
  // ---------------------------------------------------------------------------
  {
    files: SOURCE_FILES,
    rules: {
      // --- General best practices -------------------------------------------
      // Forbid console.log/info/debug; warn and error stay allowed
      "no-console": ["error", { allow: ["warn", "error"] }],

      // Imports must use the aliases (@/… or opensilex-core/…), not relative parents
      "no-restricted-imports": [
        "error",
        {
          patterns: [
            {
              group: ["../*"],
              message:
                "Use the @/… or opensilex-core/… alias instead of a relative path",
            },
          ],
        },
      ],

      // --- TypeScript -------------------------------------------------------
      // No `any`: use a real type or `unknown`
      "@typescript-eslint/no-explicit-any": "error",

      // Disable the base JS rule: the TypeScript-aware version below replaces it
      "no-unused-vars": "off",

      // Report unused variables, imports and arguments; a leading `_` opts out
      "@typescript-eslint/no-unused-vars": [
        "error",
        {
          vars: "all",
          args: "all",
          caughtErrors: "all",
          ignoreRestSiblings: false,
          varsIgnorePattern: "^_",
          argsIgnorePattern: "^_",
          caughtErrorsIgnorePattern: "^_",
        },
      ],

      "vue/no-restricted-syntax": [
        "error",
        {
          selector: "VElement[rawName=/^opensilex-/]",
          message:
            "Import the component and use its PascalCase name instead of the opensilex- prefix",
        },
      ],

      // --- Vue: file structure ----------------------------------------------
      // Block order inside a .vue file
      "vue/block-order": ["error", { order: ["template", "script", "style"] }],

      // Only <script setup> (no Options API / plain Composition API)
      "vue/component-api-style": ["error", ["script-setup"]],

      // <script> blocks must be written in TypeScript
      "vue/block-lang": ["error", { script: { lang: "ts" } }],

      // --- Vue: typing ------------------------------------------------------
      // defineEmits must use the type-based declaration
      "vue/define-emits-declaration": ["error", "type-based"],

      // defineProps must use the type-based declaration
      "vue/define-props-declaration": ["error", "type-based"],

      // Template refs must use useTemplateRef() instead of ref()
      "vue/prefer-use-template-ref": "error",

      // ref() must carry an explicit type
      "vue/require-typed-ref": "error",

      // --- Vue: dead code ---------------------------------------------------
      // Registered or imported components that are never used in the template
      "vue/no-unused-components": "error",

      // Template refs declared in the script but absent from the template
      "vue/no-unused-refs": "error",

      // --- Vue: no Bootstrap (Naive UI only) --------------------------------
      // Forbid Bootstrap classes in templates; use Naive UI components instead
      "vue/no-restricted-class": [
        "warning",
        "container-fluid",
        "row",
        "btn",
        "form-control",
        "/^col-/",
      ],
    },
  },
  prettier,
]);
