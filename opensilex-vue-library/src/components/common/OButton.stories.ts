import type { Meta, StoryObj } from "@storybook/vue3-vite";
import OButton from "./OButton.vue";
import {fn} from "storybook/test";

const meta = {
  title: "Library/OButton",
  component: OButton,
  tags: ["common"],
  argTypes: {
    variant: {
      control: "select",
      options: ["primary", "outline-primary", "secondary", "outline-info", "outline-success", "danger"],
    },
    icon: { control: "text", description: "`fa#<name>` (FontAwesome) or `bi-<name>` (Bootstrap Icons)" },
    label: { control: "text" },
    helpMessage: { control: "text" },
    small: { control: "boolean", description: "Hides the label (icon only)" },
    disabled: { control: "boolean" },
  },
  args: {
    onClick: fn()
},
} satisfies Meta<typeof OButton>;

export default meta;
type Story = StoryObj<typeof meta>;

export const GreenTheme: Story = {
  args: {
    label: "Add",
    icon: "bi-plus-lg",
    class: "greenThemeColor",
  },
};

export const OutlinePrimary: Story = {
  args: {
    label: "Edit",
    icon: "fa#pencil-alt",
    variant: "outline-primary",
  },
};

export const IconOnly: Story = {
  args: {
    label: "Edit",
    icon: "fa#pencil-alt",
    variant: "outline-primary",
    small: true,
  },
};

export const Disabled: Story = {
  args: {
    label: "Add",
    icon: "bi-plus-lg",
    class: "greenThemeColor",
    disabled: true,
  },
};

export const WithHelpMessage: Story = {
  args: {
    label: "Trait",
    helpMessage: "Help message shown on hover",
    icon: "fa#globe-americas",
    variant: "outline-primary",
  },
};
