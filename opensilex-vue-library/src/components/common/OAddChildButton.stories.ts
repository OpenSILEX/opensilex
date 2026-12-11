import type { Meta, StoryObj } from "@storybook/vue3-vite";
import { fn } from "storybook/test";
import OAddChildButton from "./OAddChildButton.vue";

const meta = {
  title: "Library/OAddChildButton",
  component: OAddChildButton,
  tags: ["common"],
  argTypes: {
    label: { control: "text", description: "Button label and tooltip (already translated by the parent)" },
    small: { control: "boolean", description: "Hides the label (icon only)" },
    disabled: { control: "boolean" },
  },
  args: {
    label: "Add child",
    onClick: fn(),
  },
} satisfies Meta<typeof OAddChildButton>;

export default meta;
type Story = StoryObj<typeof meta>;

export const Default: Story = {};

export const IconOnly: Story = {
  args: { small: true },
};

export const Disabled: Story = {
  args: { disabled: true },
};
