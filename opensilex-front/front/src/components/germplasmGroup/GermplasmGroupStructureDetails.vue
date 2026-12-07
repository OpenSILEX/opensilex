<template>
  <div v-if="props.selected?.uri" class="card">
    <div class="card-header">
      <h3 class="mb-0 d-flex align-items-center">
        <OVLIcon icon="bi#bi-clipboard" class="me-2" />
        {{ t('component.common.details-label') }}
      </h3>
    </div>

    <div class="card-body">
      <UriView :uri="props.selected.uri" />

      <TextView
        label="component.common.name"
        :value="props.selected.name"
      />

      <TextView
        label="component.common.description"
        :value="props.selected.description"
      />

      <MetadataView
        v-if="props.selected.publisher?.uri"
        :publisher="props.selected.publisher"
        :publicationDate="props.selected.publication_date"
        :lastUpdatedDate="props.selected.last_updated_date"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
import type { GermplasmGroupGetDTO } from 'opensilex-core/index';
import OVLIcon from "opensilex-vue-library/components/common/OVLIcon.vue";
import MetadataView from '@/components/common/views/MetadataView.vue';
import TextView from '@/components/common/views/TextView.vue';
import UriView from '@/components/common/views/UriView.vue';

//#region Public
const props = defineProps<{
  selected?: GermplasmGroupGetDTO | null;
}>();
//#endregion

//#region Private
//#region Plugins and services
const { t } = useI18n();
//#endregion
//#endregion
</script>
