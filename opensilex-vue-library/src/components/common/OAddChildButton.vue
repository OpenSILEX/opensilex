<template>
  <OButton
    @click="emit('click')"
    variant="outline-success"
    icon="fa#plus"
    :small="small"
    :label="label"
    :disabled="disabled"
  />
</template>

<script setup lang="ts">
import OButton from "./OButton.vue";

withDefaults(
  defineProps<{
    label?: string
    small?: boolean
    disabled?: boolean
  }>(),
  {
    label: undefined,
    small: false,
    disabled: false
  }
)

const emit = defineEmits<{
  (event: "click"): void
}>()
</script>
