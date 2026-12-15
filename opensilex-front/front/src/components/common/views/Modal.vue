<template>
  <n-modal
      v-model:show="visible"
      :mask-closable="maskClosable"
      :close-on-esc="closeOnEsc"
      :display-directive="destroyOnClose ? 'if' : 'show'"
      to="body"
      @after-enter="emit('after-enter')"
      @after-leave="emit('after-leave')"
  >
    <n-card
        class="modal-card"
        :class="'modal-card-' + modalSize"
        :style="{ width: modalWidth, maxWidth: modalWidth ? '95vw' : undefined, height: modalHeight }"
        :closable="!hideHeader && !hideCloseButton"
        :segmented="{ content: headerDivider, footer: footerDivider }"
        role="dialog"
        aria-modal="true"
        @close="hide"
    >
      <template v-if="!hideHeader" #header>
        <slot name="header"></slot>
      </template>

      <slot></slot>

      <template v-if="!hideFooter" #footer>
        <div class="modal-footer-actions">
          <slot name="footer">
            <button
                type="button"
                class="btn greenThemeColor"
                @click="hide">
              {{ t('component.common.close') }}
            </button>
          </slot>
        </div>
      </template>
    </n-card>
  </n-modal>
</template>

<script setup lang="ts">
import {ref} from 'vue';
import {useI18n} from 'vue-i18n';
import {NCard, NModal} from 'naive-ui';

//#region Public
const emit = defineEmits<{
  'after-enter': [];
  'after-leave': [];
}>();

withDefaults(defineProps<{
  modalSize?: 'sm' | 'md' | 'lg' | 'xl';
  modalWidth?: string;
  modalHeight?: string;
  hideHeader?: boolean;
  hideCloseButton?: boolean;
  headerDivider?: boolean;
  footerDivider?: boolean;
  hideFooter?: boolean;
  maskClosable?: boolean;
  closeOnEsc?: boolean;
  destroyOnClose?: boolean;
}>(), {
  modalSize: 'lg',
  hideHeader: false,
  hideCloseButton: false,
  headerDivider: true,
  footerDivider: true,
  hideFooter: false,
  maskClosable: false,
  closeOnEsc: false,
  destroyOnClose: false
});
//#endregion

//#region Private
const {t} = useI18n();

const visible = ref<boolean>(false);

function show(): void {
  visible.value = true;
}

function hide(): void {
  visible.value = false;
}
//#endregion

defineExpose({
  show,
  hide
});
</script>

<style scoped lang="scss">
.modal-card {
  width: calc(100% - 1rem);
  max-height: calc(100dvh - 1rem);
}

.modal-card :deep(.n-card-content) {
  min-height: 0;
  overflow-y: auto;
}

.modal-footer-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 0.5rem;
}

@media (min-width: 576px) {
  .modal-card {
    max-width: 500px;
    max-height: calc(100dvh - 3.5rem);
  }

  .modal-card-sm {
    max-width: 300px;
  }

  .modal-card-md {
    max-width: 500px;
  }
}

@media (min-width: 992px) {
  .modal-card-lg,
  .modal-card-xl {
    max-width: 800px;
  }
}

@media (min-width: 1200px) {
  .modal-card-xl {
    max-width: 1140px;
  }
}
</style>
