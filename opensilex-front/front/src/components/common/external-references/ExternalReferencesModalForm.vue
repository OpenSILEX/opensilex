<template>
  <Modal ref="modalRef" modalSize="lg" :hideFooter="true" :destroyOnClose="true">
    <template #header>
      <h5 class="modal-title">{{ $t('component.skos.link-external') }}</h5>
    </template>

    <opensilex-ExternalReferencesForm
      v-model:references="skosReferences"
      :includeAgroportalSearch="includeAgroportalSearch"
      :displayInsertButton="false"
      @onUpdate="update"
      @onAdd="update"
      @onDelete="update"
    />
  </Modal>
</template>

<script setup lang="ts">
import { ref, watch, useTemplateRef } from 'vue';
import ExternalReferencesForm from './ExternalReferencesForm.vue';
import Modal from '@/components/common/views/Modal.vue';

interface Props {
  references: any;
  includeAgroportalSearch?: boolean;
}

// Props
const props = defineProps<Props>();
const emit = defineEmits<{
  (e: 'onUpdate', refs: any, callback?: (res: any) => void): void;
}>();

// Internal state
const modalRef = useTemplateRef<InstanceType<typeof Modal>>('modalRef');
const skosReferences = ref(props.references);

// Keep local copy in sync with parent
watch(
  () => props.references,
  (newVal) => {
    skosReferences.value = newVal;
  }
);

// Show/hide modal
const show = () => {
  modalRef.value?.show();
};

const hide = () => {
  modalRef.value?.hide();
};

// Reset logic (optional - from original class version)
const currentRelation = ref('');
const currentExternalUri = ref('');

const resetForm = () => {
  currentRelation.value = '';
  currentExternalUri.value = '';
};

const resetExternalUriForm = () => {
  currentExternalUri.value = '';
  // validator reset logic if applicable
};

// Update method with optional async handling
const update = async (refs: any) => {
  return new Promise((resolve, reject) => {
    emit('onUpdate', refs, (result?: any) => {
      if (result instanceof Promise) {
        result.then(resolve).catch(reject);
      } else {
        resolve(result);
      }
    });
  });
};

// Expose methods to parent
defineExpose({
  show,
  hide,
});
</script>
