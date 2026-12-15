<template>
  <n-tooltip trigger="hover" placement="bottom">
    <template #trigger>
      <!-- span: a disabled button receives no mouse event, so it couldn't show its tooltip -->
      <span>
        <n-button
            class="map-tool-button"
            size="small"
            :type="active ? 'primary' : 'default'"
            :color="active ? undefined : '#fff'"
            :text-color="active ? undefined : '#333'"
            :disabled="disabled"
            @click="emit('click')"
        >
          <template #icon>
            <OIcon :icon="icon"/>
          </template>
        </n-button>
      </span>
    </template>
    {{ t(label) }}
  </n-tooltip>
</template>

<script setup lang="ts">
import {useI18n} from 'vue-i18n';
import {NButton, NTooltip} from 'naive-ui';
import OIcon from 'opensilex-vue-library/components/common/OIcon.vue';

/**
 * Icon button with a tooltip, displayed over a map (experiment map, global map).
 */

//#region Public
const emit = defineEmits<{
  click: []
}>();

defineProps<{
  /** Icon, e.g. "fa#crosshairs" */
  icon: string
  /** Translation key of the tooltip */
  label: string
  disabled?: boolean
  /** Shows the button as pressed (e.g. its panel is open) */
  active?: boolean
}>();
//#endregion

//#region Private
const {t} = useI18n();
//#endregion
</script>

<style scoped lang="scss">
.map-tool-button {
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.3);
}
</style>
