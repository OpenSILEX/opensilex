<template>
    <div>
        <div v-html="renderedMarkdown" class="markdown-content"></div>
        <div class="DataverseHelpOkButton">
            <button type="button" class="btn greenThemeColor" @click="onOk">
                {{ t('component.common.ok') }}
            </button>
        </div>
    </div>
</template>

<script setup lang="ts">
import { computed, inject } from "vue";
import { useI18n } from "vue-i18n";
import { marked } from "marked";
import type OpenSilexVuePlugin from "@/models/OpenSilexVuePlugin";
import DataverseHelpFR from "@dataverse/components/datasets/DataverseHelpFR.md?raw";
import DataverseHelpEN from "@dataverse/components/datasets/DataverseHelpEN.md?raw";

//#region Public
const emit = defineEmits<{
    hideBtnIsClicked: []
}>();
//#endregion

//#region Private
const opensilex = inject<OpenSilexVuePlugin>("$opensilex")!;
const { t } = useI18n();

const lang = computed<string>(() => opensilex.$store.getters.language);
const renderedMarkdown = computed<string>(() =>
    marked.parse(lang.value === "fr" ? DataverseHelpFR : DataverseHelpEN, { async: false })
);

function onOk(): void {
    emit("hideBtnIsClicked");
}
//#endregion
</script>

<style scoped lang="scss">
.DataverseHelpOkButton {
    display: flex;
    justify-content: flex-end;
    margin-top: 15px;
}
</style>
