import type { Meta, StoryObj } from "@storybook/vue3-vite";
import OCard from "./OCard.vue";

const meta = {
  title: "Library/OCard",
  component: OCard,
  tags: ["common"],
  argTypes: {
    label: { control: "text", description: "Titre de la carte (déjà traduit par le parent)" },
    icon: { control: "text", description: "`fa#<nom>` (FontAwesome) ou `bi-<nom>` (Bootstrap Icons)" },
    noHeader: { control: "boolean" },
    noFooter: { control: "boolean" },
  },
  args: {
    label: "informations",
    icon: "bi-clipboard",
    noHeader: false,
    noFooter: false,
  },
  render: (args) => ({
    components: { OCard },
    setup: () => ({ args }),
    template: `
      <OCard v-bind="args">
        <template #body>Contenu de la carte</template>
        <template #footer>Pied de carte</template>
      </OCard>`,
  }),
} satisfies Meta<typeof OCard>;

export default meta;
type Story = StoryObj<typeof meta>;

export const Default: Story = {};
export const WithoutIcon: Story = {
  args: { icon: undefined },
};

export const WithoutHeader: Story = {
  args: { noHeader: true },
};

export const WithoutFooter: Story = {
  args: { noFooter: true },
};

export const WithHeaderSlots: Story = {
  render: (args) => ({
    components: { OCard },
    setup: () => ({ args }),
    template: `
      <OCard v-bind="args">
        <template #header><span class="ms-3 text-muted">sous-titre</span></template>
        <template #rightHeader><button class="btn btn-outline-primary btn-sm">Action</button></template>
        <template #body>Contenu de la carte</template>
      </OCard>`,
  }),
  args: { noFooter: true },
};

export const FontAwesomeIcon: Story = {
  args: { icon: "fa#globe-americas" },
};
