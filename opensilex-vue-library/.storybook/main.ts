import type { StorybookConfig } from "@storybook/vue3-vite";

// Le plugin Vue est fourni par le vite.config.ts de la librairie, chargé automatiquement par Storybook.
const config: StorybookConfig = {
  stories: ["../src/**/*.stories.@(js|ts)"],
  framework: "@storybook/vue3-vite",
};

export default config;
