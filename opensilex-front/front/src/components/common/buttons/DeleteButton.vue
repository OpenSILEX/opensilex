<template>
    <OButton
      :label="t(label)"
      :small="small"
      :disabled="disabled"
      variant="outline-danger"
      icon="fa#trash-alt"
      @click="openModal"
    />

    <Modal ref="modalRef" modalSize="sm" :hideHeader="true">
      {{ t('component.common.delete-confirmation') }}

      <template #footer>
        <button type="button" class="btn btn-secondary" @click="closeModal">
          {{ t('component.common.cancel') }}
        </button>
        <button type="button" class="btn btn-danger" @click="confirmDelete">
          {{ t('component.common.delete') }}
        </button>
      </template>
    </Modal>
</template>

<script setup lang="ts">
import { useTemplateRef } from 'vue'
import Modal from '@/components/common/views/Modal.vue'
import { useI18n } from 'vue-i18n'
import OButton from "opensilex-vue-library/components/common/OButton.vue";

const props = defineProps<{
  label: string
  small: boolean
  disabled?: boolean
}>()

const emit = defineEmits<{
  (e: 'click'): void
}>()

const { t } = useI18n()

const modalRef = useTemplateRef<InstanceType<typeof Modal>>('modalRef')

function openModal() {
  modalRef.value?.show()
}

function closeModal() {
  modalRef.value?.hide()
}

function confirmDelete() {
  modalRef.value?.hide()
  emit('click')
}
</script>

<style scoped lang="scss">
</style>
