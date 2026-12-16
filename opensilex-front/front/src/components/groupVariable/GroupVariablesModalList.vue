<template>
  <Modal ref="modalRef" modalSize="xl" :hideHeader="true">
    <GroupVariablesList
      v-if="loadList"
      ref="groupVariableSelection"
      :maximumSelectedRows="maximumSelectedRows"
      iconNumberOfSelectedRow="fa#fa-flask-vial"
    />

    <template #footer>
      <button type="button" class="btn btn-secondary" @click="hide(false)">
        {{ $t('component.common.close') }}
      </button>
      <button type="button" class="btn greenThemeColor" @click="hide(true)">
        {{ $t('component.common.validateSelection') }}
      </button>
    </template>
  </Modal>
</template>

<script setup lang="ts">
import { ref, useTemplateRef } from 'vue';
import Modal from '@/components/common/views/Modal.vue';
import GroupVariablesList from './GroupVariablesList.vue';

defineProps<{
  maximumSelectedRows?: number;
}>();

const emit = defineEmits<{
  (e: 'onValidate', value: any): void
  (e: 'onValidateEmpty'): void
}>()

const modalRef = useTemplateRef<InstanceType<typeof Modal>>('modalRef');
const loadList = ref(false);

const groupVariableSelection = ref();

function show() {
  loadList.value = true;
  modalRef.value?.show();
}

function hide(validate: boolean) {
  if (!validate) {
    // Cas bouton "Fermer" -> fermer directement
    modalRef.value?.hide();
    loadList.value = false;
    return;
  }
  // Cas bouton "Valider" -> passe par validateAndSubmit
  validateAndSubmit();
}

function validateAndSubmit() {
  const selected = groupVariableSelection.value?.getSelected?.() ?? [];
  if (!selected.length) {
    // Pas de sélection -> ne pas fermer, juste prévenir le parent
    emit('onValidateEmpty');
    return;
  }
  emit('onValidate', selected);
  modalRef.value?.hide();
  loadList.value = false;
}

// Appelés depuis l’extérieur
function selectItem(row: any) {
  groupVariableSelection.value?.onItemSelected(row);
}

function unSelect(row: any) {
  groupVariableSelection.value?.onItemUnselected(row);
}

// Expose API pour le parent
defineExpose({
  show,
  hide,
  selectItem,
  unSelect,
});
</script>
