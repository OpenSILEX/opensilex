<template>
  <OButton
    @click="$emit('click')"
    variant="outline-info"
    :small="small"
    :label="t(label)"
    :disabled="disabled"
    icon="fa#globe-americas"
  />
</template>

<script setup lang="ts">
import { useI18n } from "vue-i18n";
import OButton from "opensilex-vue-library/components/common/OButton.vue";

const { t } = useI18n();

defineProps<{
  label: string;
  small?: boolean;
  disabled?: boolean;
}>();

defineEmits<{
  (e: 'click'): void;
}>();
</script>
