<template>
  <Modal
    ref="modalRef"
    modalSize="md"
    :hideCloseButton="true"
    :headerDivider="false"
    :footerDivider="false"
    :maskClosable="true"
    :destroyOnClose="true"
  >
    <template #header>
      <h4><i>{{ t("FavoritesHelp.title") }}</i></h4>
    </template>

      <p>{{ t("FavoritesHelp.body") }}
      <OIcon icon="fa#star" class="sm" /></p>

    <template #footer>
      <button type="button" class="btn greenThemeColor" @click="hide">
        {{ t("component.common.ok") }}
      </button>
    </template>
  </Modal>
</template>

<script setup lang="ts">
import OIcon from "opensilex-vue-library/components/common/OIcon.vue";
import { useTemplateRef } from "vue";
import { useI18n } from "vue-i18n";
import Modal from "@/components/common/views/Modal.vue";

const { t } = useI18n();
const modalRef = useTemplateRef<InstanceType<typeof Modal>>("modalRef");

function show(): void {
  modalRef.value?.show();
}

function hide(): void {
  modalRef.value?.hide();
}

defineExpose({ show, hide });
</script>

<i18n>
en:
  FavoritesHelp:
    title: About favorites
    body: You can add a scientific object, an experiment or a device as favorite by going to its description and clicking on the icon

fr:
  FavoritesHelp:
    title: À propos des favoris
    body: Vous pouvez ajouter un objet scientifique, une expérimentation ou un appareil comme favori en vous rendant sur sa description et en cliquant sur l'icône 
</i18n>
