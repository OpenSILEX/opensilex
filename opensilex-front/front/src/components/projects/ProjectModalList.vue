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
        <i class="bi bi-search"></i>
        {{ $t('component.project.filter-description') }}
      </div>
    </template>

    <div class="modal-body">
      <ProjectList
        ref="projectSelection"
        :isSelectable="true"
        :noActions="true"
        :pageSize="5"
        :noUpdateURL="true"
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
import Modal from "@/components/common/views/Modal.vue";
import ProjectList from "@/components/projects/ProjectList.vue";

const projectSelection = ref<any>(null)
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

async function show() {
  modalRef.value?.show()
  await nextTick()
  emit('shown')
}

function hide(validate: boolean) {
  modalRef.value?.hide()
  if (validate) {
    emit('onValidate', projectSelection.value?.getSelected?.() ?? [])
  } else {
    emit('onClose')
  }
}

function selectItem(row: any) {
  projectSelection.value?.onItemSelected?.(row)
}

function unSelect(row: any) {
  projectSelection.value?.onItemUnselected?.(row)
}

function refresh() {
  projectSelection.value?.refresh?.()
}

defineExpose({
  show,
  hide,
  selectItem,
  unSelect,
  refresh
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
}
</style>
