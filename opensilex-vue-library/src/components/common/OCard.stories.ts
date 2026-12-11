import type { Decorator, Meta, StoryObj } from "@storybook/vue3-vite";
import OCard from "./OCard.vue";
import OButton from "./OButton.vue";

const meta = {
  title: "Library/OCard",
  component: OCard,
  tags: ["common"],
  argTypes: {
    label: { control: "text", description: "Card title (already translated by the parent)" },
    icon: { control: "text", description: "`fa#<name>` (FontAwesome) or `bi-<name>` (Bootstrap Icons)" },
    noHeader: { control: "boolean" },
    noFooter: { control: "boolean" },
  },
  args: {
    label: "Title",
    icon: "bi-clipboard",
    noHeader: false,
    noFooter: false,
  },
  render: (args) => ({
    components: { OCard },
    setup: () => ({ args }),
    template: `
      <OCard v-bind="args">
        <template #body>Card content</template>
        <template #footer>Card footer</template>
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

const withWidth = (width: string): Decorator =>
        (story) => ({
          components: { story },
          template: `<div style="width: ${width}"><story /></div>`,
        });

export const WithoutFooter: Story = {
  name: "Without footer - Large",
  decorators: [withWidth("40vw")],
  args: { noFooter: true },
};

export const WithHeaderSlots: Story = {
  name: "With header slot - Medium",
  decorators: [withWidth("30vw")],
  args: { label: undefined },
  render: (args) => ({
    components: { OCard, OButton },
    setup: () => ({ args }),
    template: `
      <OCard v-bind="args">
        <template #header><span class="ms-3 text-muted">Title without label prop</span></template>
        <template #rightHeader><OButton label="Action" variant="outline-primary" icon="bi-pencil" /></template>
        <template #body>Card content</template>
      </OCard>`,
  }),
};

export const OtherIcon: Story = {
  name: "Other icon - Small",
  decorators: [withWidth("20vw")],
  args: { icon: "fa#globe-americas" },
};
