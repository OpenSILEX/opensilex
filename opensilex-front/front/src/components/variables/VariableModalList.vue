<template>
  <Modal
    ref="modalRef"
    modalWidth="1400px"
    :closeOnEsc="true"
    :destroyOnClose="true"
    :headerDivider="false"
    :footerDivider="false"
    @after-leave="emit('hide')"
  >
    <template #header>
      <div class="modal-title">
        <OIcon icon="fa#vials" />
        {{ t('component.variable.modal-title') }}
      </div>
    </template>

    <div class="modal-body">
      <opensilex-VariableList
        ref="variableSelection"
        :noActions="true"
        :pageSize="5"
        :filtersInitiallyCollapsed="true"
        :maximumSelectedRows="maximumSelectedRows"
        :withAssociatedData="withAssociatedData"
        :experiment="experiment"
        :objects="objects"
        :devices="devices"
        @select="$emit('select', $event)"
        @unselect="$emit('unselect', $event)"
        @selectall="$emit('selectall', $event)"
      />
    </div>

    <template #footer>
      <n-space justify="end">
        <n-button tertiary @click="hide(false)">
          {{ $t('component.common.close') }}
        </n-button>
        <n-button type="primary" class="greenThemeColor" @click="hide(true)">
          {{ $t('component.common.validateSelection') }}
        </n-button>
      </n-space>
    </template>
  </Modal>
</template>

<script setup lang="ts">
import { ref, nextTick, useTemplateRef } from 'vue'
import { NButton, NSpace } from 'naive-ui'
import { useI18n } from 'vue-i18n'
import Modal from "@/components/common/views/Modal.vue";
import OIcon from "opensilex-vue-library/components/common/OIcon.vue";

const { t } = useI18n()

const variableSelection = ref<any>(null)
const modalRef = useTemplateRef<InstanceType<typeof Modal>>('modalRef')

const props = defineProps<{
  maximumSelectedRows?: number
  withAssociatedData?: boolean
  experiment?: any
  objects?: any
  devices?: any
}>()

const emit = defineEmits<{
  (e: 'onValidate', value: any[]): void
  (e: 'onClose'): void
  (e: 'shown'): void
  (e: 'hide'): void
  (e: 'select', value: any): void
  (e: 'unselect', value: any): void
  (e: 'selectall', value: any): void
}>()

async function show() {
  modalRef.value?.show()
  await nextTick()
  emit('shown')
}

function hide(validate: boolean) {
  // on ferme toujours la modale
  modalRef.value?.hide()
  // puis on remonte le contenu si validation
  if (validate) {
    const sel = variableSelection.value?.getSelected?.()
      ?? variableSelection.value?.getSelectedUris?.()
      ?? []
    emit('onValidate', sel)
  } else {
    emit('onClose')
  }
}

function selectItem(row: any) {
  variableSelection.value?.onItemSelected?.(row)
}
function unSelect(row: any) {
  variableSelection.value?.onItemUnselected?.(row)
}
// function setInitiallySelectedItems(items: Array<any>) {
//   variableSelection.value?.setInitiallySelectedItems?.(items)
// }

function setInitiallySelectedItems(items: Array<any>) {
  // 1) charger la sélection côté liste
  variableSelection.value?.setInitiallySelectedItems?.(items)
  // 2) synchroniser l’UI de la page courante (checkbox)
  syncSelectionToUI()
}

async function syncSelectionToUI() {
  // rafraîchir en gardant la sélection, puis laisser la table se (re)monter
  variableSelection.value?.refreshWithKeepingSelection?.()
  await nextTick()
  // premier passage : cocher ce qui est visible
  variableSelection.value?.applySelectionToPage?.()
  // second passage après un micro délai pour couvrir les rendus async
  await new Promise(r => setTimeout(r, 50))
  variableSelection.value?.applySelectionToPage?.()
}


function refresh() {
  variableSelection.value?.refresh?.()
}
function refreshWithKeepingSelection() {
  variableSelection.value?.refreshWithKeepingSelection?.()
}

function applySelectionToPage() {
  variableSelection.value?.applySelectionToPage?.()
}

defineExpose({
  show,
  hide,
  selectItem,
  unSelect,
  setInitiallySelectedItems,
  refresh,
  refreshWithKeepingSelection,
  applySelectionToPage
})
</script>

<style scoped>
.modal-title {
  display: flex;
  align-items: center;
  gap: .5rem;
}
.modal-body {
  padding: 8px 0;
  max-height: calc(100vh - 200px);
  overflow-y: auto;
}
</style>
