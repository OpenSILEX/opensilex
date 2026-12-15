<template>
  <div>
    <div v-if="!safeFacilities.length" id="no-facilities">
      {{ t('FacilitiesModalList.no_facilities') }}
    </div>

    <n-button
      v-else-if="safeFacilities.length === 1"
      class="greenThemeColorText"
      text
      @click="showPopup"
    >
      {{ safeFacilities[0].name }}
    </n-button>

    <n-button
      v-else
      class="greenThemeColorText"
      text
      @click="showPopup"
    >
      {{ safeFacilities[0].name + ' ...' }}
      <span class="badge badge-pill greenThemeColor">
        {{ '+' + (safeFacilities.length - 1) }}
      </span>
    </n-button>

    <Modal
      ref="modalRef"
      modalWidth="65%"
      modalHeight="90%"
      :hideFooter="true"
      :headerDivider="false"
      :maskClosable="true"
      :closeOnEsc="true"
      :destroyOnClose="true"
    >
      <template #header>{{ t('FacilitiesModalList.title', [hostNameForTitle]) }}</template>

      <div id="facility-view">
        <opensilex-FacilitiesView
          :withActions="true"
          @onUpdate="emitOnCRUD"
          @onCreate="emitOnCRUD"
          @onDelete="emitOnCRUD"
          :facilities="safeFacilities"
          :site="currentSite"
          :isSelectable="false"
          isScrollable
        />
      </div>
    </Modal>
  </div>
</template>

<script setup lang="ts">
import { computed, useTemplateRef } from 'vue'
import { useI18n } from 'vue-i18n'
import { NButton } from 'naive-ui'
import Modal from '@/components/common/views/Modal.vue'
import type { NamedResourceDTO } from 'opensilex-core/model/namedResourceDTO'

const { t } = useI18n()

const emit = defineEmits<{
  (e: 'onCRUD'): void
}>()

const props = withDefaults(defineProps<{
  facilities: NamedResourceDTO[]
  currentSite?: NamedResourceDTO | null
  hostNameForTitle?: string
}>(), {
  currentSite: null,
  hostNameForTitle: ''
})

const modalRef = useTemplateRef<InstanceType<typeof Modal>>('modalRef')

const safeFacilities = computed(() => Array.isArray(props.facilities) ? props.facilities : [])

function emitOnCRUD() {
  emit('onCRUD')
}

function showPopup() {
  modalRef.value?.show()
}
</script>

<style lang="scss">
#name, #no-facilities {
  padding: 0;
}

#facility-view {
  padding-top: 5%;
}

</style>

<i18n>
en:
  FacilitiesModalList:
    title: "Facilities of {0}"
    no_facilities: "No facilities"
fr:
  FacilitiesModalList:
    title: "Installations de {0}"
    no_facilities: "Aucune installation"
</i18n>
