<template>
  <OVLButton
    @click=" () => emit('click')"
    :label="label && t(label)"
    class="helpButton"
    :variant="variant"
    :disabled="disabled"
    :small="small"
    icon="fa#question"
  />
</template>

<script setup lang="ts">

import { useI18n } from "vue-i18n";
import OVLButton from "opensilex-vue-library/components/common/OVLButton.vue";

const { t } = useI18n();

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
  color: #00A28C;
  border: none;
  height: 30px;
  padding: .375rem .75rem
}
  
.helpButton:hover {
  background-color: #00A28C;
  color: #f1f1f1
}
</style>
