<template>
  <Modal
    ref="modalRef"
    modalSize="md"
    :maskClosable="true"
  >
    <template #header>
      {{ t('component.annotation.details') }}
    </template>

    <div class="details-container">
      <p>
        <strong>URI :</strong>
        <opensilex-UriLink
          :uri="props.annotationDetails?.uri"
          :value="props.annotationDetails?.uri"
        />
      </p>

      <p>
        <strong>{{ t('component.annotation.motivation') }} :</strong>
        {{ props.annotationDetails?.motivation?.name || t('component.common.not-specified') }}
      </p>

      <p>
        <strong>{{ t('component.annotation.publisher') }} :</strong>
        {{ props.annotationDetails?.publisher || t('component.common.not-specified') }}
      </p>

      <p>
        <strong>{{ t('component.annotation.published') }} :</strong>
        {{ formatDate(props.annotationDetails?.published) || t('component.common.not-specified') }}
      </p>

      <p>
        <strong>{{ t('component.annotation.description') }} :</strong>
        {{ props.annotationDetails?.description || t('component.common.not-specified') }}
      </p>
    </div>

    <template #footer>
      <button type="button" class="helpButton" @click="hide">
        OK
      </button>
    </template>
  </Modal>
</template>

<script setup lang="ts">
import { inject, useTemplateRef } from 'vue'
import { useI18n } from 'vue-i18n'
import type { OpenSilexVuePlugin } from '@/models/OpenSilexVuePlugin'
import Modal from '@/components/common/views/Modal.vue'

type AnnDetails = {
  uri?: string
  motivation?: { name?: string }
  publisher?: string
  published?: string
  description?: string
}

const props = defineProps<{
  annotationDetails?: AnnDetails
}>()

const { t } = useI18n()
const opensilex = inject<OpenSilexVuePlugin>('$opensilex')!
const modalRef = useTemplateRef<InstanceType<typeof Modal>>('modalRef')

function show(): void {
  modalRef.value?.show()
}

function hide(): void {
  modalRef.value?.hide()
}

function formatDate(dateStr?: string): string {
  if (!dateStr) return ''
  return opensilex.$dateTimeFormatter.formatLocalFixedDateTime(dateStr)
}

defineExpose({
  show,
  hide
})
</script>

<style scoped>
.details-container {
  text-align: left;
  padding: 4px 4px;
}

.helpButton {
  color: #f1f1f1;
  background-color: #00A28C;
  border: none;
  border-radius: 4px;
  padding: 6px 12px;
}

.helpButton:hover {
  background-color: #00A2B0;
  color: #f1f1f1;
  border: none;
}
</style>
