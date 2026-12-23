<template>
  <div>
    <div class="row clearfix" :style="small ? 'padding: 8px 20px;' : ''">
      <div class="d-inline-block w-100 float-left tabsButtons">
        <!-- Zone des boutons -->
        <slot name="buttons"></slot>

        <!-- Bouton retour -->
        <button
          v-if="returnButton"
          type="button"
          :title="t('component.common.return-to-list')"
          class="btn mr-2 h-100 back-button"
          @click="returnTo ? router.push(returnTo) : router.go(-1)"
        >
          <OIcon
            class="icon-title back-button-icon"
            icon="bi#bi-arrow-90deg-left"
          />
        </button>

        <!-- Slot principal -->
        <slot></slot>
      </div>

      <!-- Slot retour derniere page -->
      <div class="card-header-right">
        <slot name="rightHeader"></slot>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
import {useRouter} from "vue-router";
import OIcon from "opensilex-vue-library/components/common/OIcon.vue";

defineProps<{
  returnToTitle?: string;
  returnButton?: boolean;
  returnTo?: string;
  small?: boolean;
}>();

const { t } = useI18n();
const router = useRouter()
</script>

<style scoped lang="scss">
.tabsButtons {
  display: flex !important;
}
button {
  margin-left: 1%;
}
</style>
