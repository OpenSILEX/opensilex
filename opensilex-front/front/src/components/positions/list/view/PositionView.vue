<template>
  <div>
    <opensilex-UriListView
      :label="t('PositionView.targets')"
      :list="targets"
    />

    <opensilex-GeometryView
      label="component.common.geometry.geometry-title"
      :value="positionObject?.point"
    />

    <opensilex-StringView
      label="component.common.geometry.x"
      :value="positionObject?.x"
    />

    <opensilex-StringView
      label="component.common.geometry.y"
      :value="positionObject?.y"
    />

    <opensilex-StringView
      label="component.common.geometry.z"
      :value="positionObject?.z"
    />

    <opensilex-TextView
      v-if="positionObject"
      label="component.common.geometry.textual-position"
      :value="positionObject.text"
    />
  </div>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n'
import type { GeoJsonObject } from 'opensilex-core/model/geoJsonObject'
import type { UriLinkDescription } from '@/components/common/views/UriListView.vue'

export interface PositionFormObject {
  point?: GeoJsonObject
  x?: string
  y?: string
  z?: string
  text?: string
}

const { t } = useI18n();

withDefaults(defineProps<{
  positionObject?: PositionFormObject
  targets?: UriLinkDescription[]
}>(), {
  positionObject: undefined,
  targets: () => []
})
</script>

<i18n>
en:
  PositionView:
    targets: Targets

fr:
  PositionView:
    targets: Concerne
</i18n>