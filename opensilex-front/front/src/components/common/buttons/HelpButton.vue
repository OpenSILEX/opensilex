<template>

  <Button
    @click=" () => emit('click')"
    :label="label"
    class="helpButton"
    :variant="variant"
    :disabled="disabled"
    :small="small"
    icon="fa#question"
  />
</template>

<script setup lang="ts">

import Button from "@/components/common/buttons/Button.vue";

withDefaults(
    defineProps<{
      label?: string;
      small?: boolean;
      disabled?: boolean;
      variant?: string
    }>(),
    {
      variant: "outline-info"
    }
)

const emit = defineEmits(["click"]);

</script>

<style scoped lang="scss">

.helpButton {
  background-color: #00A28C;
  color: #f1f1f1;
  border: none;
}
  
.helpButton:hover {
  color: #00A28C;
  background-color: transparent;
}
</style>
