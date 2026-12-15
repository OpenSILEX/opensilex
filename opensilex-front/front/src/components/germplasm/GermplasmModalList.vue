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
        <OIcon icon="fa#magnifying-glass" />
        {{ $t('component.germplasms.list.selectLabel') }}
      </div>
    </template>

    <div class="card">
      <GermplasmList
          ref="germplasmSelection"
          :isSelectable="true"
          :noActions="true"
          :pageSize="5"
          :noUpdateURL="true"
          :experimentUri="experiment"
          @select="$emit('select', $event)"
          @unselect="$emit('unselect', $event)"
          @selectall="$emit('selectall', $event)"
      ></GermplasmList>
    </div>

    <template #footer>
      <n-space justify="end">
        <n-button secondary @click="hide(false)">
          {{ $t('component.common.close') }}
        </n-button>
        <n-button class="greenThemeColor" @click="hide(true)">
          {{ $t('component.common.validateSelection') }}
        </n-button>
      </n-space>
    </template>
  </Modal>
</template>

<script setup lang="ts">
import { ref, nextTick, useTemplateRef } from 'vue'
import { NButton, NSpace } from 'naive-ui'
import Modal from "@/components/common/views/Modal.vue";
import GermplasmList from "@/components/germplasm/GermplasmList.vue";
import OIcon from "opensilex-vue-library/components/common/OIcon.vue";

defineProps<{
  /**
   * Set an experiment uri, in this case we don't show experiment filter and show only germplasms of this experiment
   */
  experiment?: string
}>()

const germplasmSelection = ref<any>(null)
const modalRef = useTemplateRef<InstanceType<typeof Modal>>('modalRef')

const emit = defineEmits<{
  onValidate: [value: any[]]
  onClose: []
  shown: []
  hide: []
  select: [value: any]
  unselect: [value: any]
  selectall: [value: any]
}>()

function selectItem(row) {
  germplasmSelection.value?.onItemSelected?.(row)
}

function unSelect(row) {
  germplasmSelection.value?.onItemUnselected?.(row)
}

function setInitiallySelectedItems(initiallySelectedItems: Array<any>) {
  germplasmSelection.value?.setInitiallySelectedItems?.(initiallySelectedItems)
}

async function show() {
  modalRef.value?.show()
  await nextTick()
  emit('shown')
}

function refresh() {
  germplasmSelection.value?.refresh?.()
}

function hide(validate: boolean) {
  modalRef.value?.hide()
  if (validate) {
    emit('onValidate', germplasmSelection.value?.getSelected?.() ?? [])
  } else {
    emit('onClose')
  }
}

defineExpose({
  show,
  hide,
  selectItem,
  unSelect,
  setInitiallySelectedItems,
  refresh
})
</script>

<style scoped lang="scss">
.modal-title {
  display: flex;
  align-items: center;
  gap: .5rem;
}
</style>
