<template>
  <OButton
    v-if="!automaticToogle"
    @click="$emit('click', {})"
    variant="outline-success"
    :small="small"
    :label="t(label)"
    :disabled="disabled"
  >
    <template #icon>
      <OIcon v-if="!detailVisible" icon="fa#eye" />
      <OIcon v-else icon="fa#eye-slash" />
    </template>
  </OButton>

  <OButton
    v-else
    @click="automaticToogleClick"
    variant="outline-success"
    :small="small"
    :label="t(label)"
    :disabled="disabled"
  >
    <template #icon>
      <OIcon v-if="automaticSwitch" icon="fa#eye" />
      <OIcon v-else icon="fa#eye-slash" />
    </template>
  </OButton>
</template>

<script lang="ts" setup>
import { ref }  from 'vue';
import { useI18n } from "vue-i18n";
import OButton from "opensilex-vue-library/components/common/OButton.vue";
import OIcon from "opensilex-vue-library/components/common/OIcon.vue";

const { t } = useI18n();

const props = defineProps<{
  label: string;
  small?: boolean;
  disabled?: boolean;
  detailVisible?: boolean;
  automaticToogle?: boolean;
}>();

const emit = defineEmits<{
  (e: 'click', payload: {}): void;
}>();

const automaticSwitch = ref(true);

function automaticToogleClick() {
  emit('click', {});
  automaticSwitch.value = !automaticSwitch.value;
}
</script>

<style scoped lang="scss">
</style>
