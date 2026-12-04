<template>
    <Modal ref="modalRef">
        <template #header>
            <FormHeader :title="formTitle" icon="ik#ik-file-text" />
        </template>

        <n-form ref="formRef" :model="form" :rules="rules" label-placement="top" :show-label="false">
            <n-form-item path="description.datasetUri">
                <UriForm
                    v-model:uri="form.description.datasetUri"
                    v-model:generated="uriGenerated"
                    label="DatasetForm.uri"
                    helpMessage="DatasetForm.uri-help"
                />
            </n-form-item>

            <n-form-item path="description.experiment">
                <ExperimentSelector
                    :key="experimentSelectorRefreshKey"
                    v-model:experiments="form.description.experiment"
                    :required="true"
                    label="DatasetForm.experiment"
                />
            </n-form-item>

            <n-form-item path="description.title">
                <InputForm
                    v-model:value="form.description.title"
                    :required="true"
                    label="DatasetForm.title"
                    helpMessage="DatasetForm.title-help"
                    type="text"
                />
            </n-form-item>

            <n-form-item path="description.productionDate">
                <DateForm
                    v-model:value="form.description.productionDate"
                    :required="true"
                    label="DatasetForm.productionDate"
                    helpMessage="DatasetForm.productionDate-help"
                />
            </n-form-item>

            <n-form-item path="description.authors">
                <PersonSelector
                    class="person-selector"
                    v-model:persons="form.description.authors"
                    :multiple="true"
                    :required="true"
                    label="DatasetForm.authors"
                    helpMessage="DatasetForm.authors-help"
                />
            </n-form-item>

            <n-form-item path="description.contacts">
                <PersonSelector
                    class="person-selector"
                    v-model:persons="form.description.contacts"
                    :multiple="true"
                    :required="true"
                    personPropertyExistsCondition="email"
                    label="DatasetForm.contacts"
                    helpMessage="DatasetForm.contacts-help"
                />
            </n-form-item>

            <n-form-item path="description.datasetLanguage">
                <FormSelector
                    v-model:selected="form.description.datasetLanguage"
                    :options="datasetAvailableLanguages"
                    :required="true"
                    label="DatasetForm.datasetLanguage"
                    helpMessage="DatasetForm.datasetLanguage-help"
                    :placeholder="t('DatasetForm.placeholder-datasetLanguage')"
                />
            </n-form-item>

            <n-form-item path="description.datasetMetadataLanguage">
                <FormSelector
                    v-model:selected="form.description.datasetMetadataLanguage"
                    :options="datasetAvailableMetadataLanguages"
                    :required="true"
                    label="DatasetForm.datasetMetadataLanguage"
                    helpMessage="DatasetForm.datasetMetadataLanguage-help"
                    :placeholder="t('DatasetForm.placeholder-datasetMetadataLanguage')"
                />
            </n-form-item>

            <n-form-item path="description.dataverseAlias">
                <InputForm
                    v-model:value="form.description.dataverseAlias"
                    :required="true"
                    label="DatasetForm.dataverseAlias"
                    helpMessage="DatasetForm.dataverseAlias-help"
                    :placeholder="t('DatasetForm.placeholder-dataverseAlias')"
                    type="text"
                />
            </n-form-item>

            <n-form-item path="description.dataverseAPIKey">
                <InputForm
                    v-model:value="form.description.dataverseAPIKey"
                    :required="true"
                    label="DatasetForm.dataverseAPIKey"
                    :helpMessage="helpMessageAPIToken"
                    :placeholder="t('DatasetForm.placeholder-dataverseAPIKey')"
                    type="text"
                />
            </n-form-item>
        </n-form>

        <template #footer>
            <FormFooter @cancel="hide" @submit="submit" />
        </template>
    </Modal>
</template>

<script setup lang="ts">
import { computed, inject, onMounted, ref, useTemplateRef } from "vue";
import { useI18n } from "vue-i18n";
import { NForm, NFormItem } from "naive-ui";
import type { FormRules } from "naive-ui";
import { DataverseService } from "@dataverse/lib";
import type HttpResponse from "@dataverse/lib/HttpResponse";
import type { OpenSilexResponse } from "@dataverse/lib/HttpResponse";
import OesoDataverse from "@dataverse/ontology/OesoDataverse";
import type OpenSilexVuePlugin from "@/models/OpenSilexVuePlugin";
import Modal from "@/components/common/views/Modal.vue";
import FormHeader from "@/components/common/forms/FormHeader.vue";
import UriForm from "@/components/common/forms/UriForm.vue";
import ExperimentSelector from "@/components/experiments/ExperimentSelector.vue";
import InputForm from "@/components/common/forms/InputForm.vue";
import DateForm from "@/components/common/forms/DateForm.vue";
import PersonSelector from "@/components/persons/PersonSelector.vue";
import FormSelector from "@/components/common/forms/FormSelector.vue";
import FormFooter from "@/components/common/forms/FormFooter.vue";
import type { SelectorItem } from "@/components/common/forms/CustomTreeselect.vue";
import useModalFormLogic, {
    type ModalFormEmits,
    type ModalFormProps
} from "@/composables/useModalFormLogic";
import {
    requiredNotEmpty,
    requiredTrimmed
} from "@/models/FormFieldsFormatter";

//#region Public
const emit = defineEmits<ModalFormEmits>();
const props = withDefaults(defineProps<ModalFormProps>(), {
    createTitle: "DatasetList.add",
    editTitle: "DatasetList.add"
});
//#endregion

//#region Private
interface DatasetFormModel {
    description: {
        experiment?: string;
        title: string;
        authors: string[];
        contacts: string[];
        datasetLanguage?: string;
        datasetMetadataLanguage?: string;
        deprecated?: boolean;
        productionDate: string | null;
        datasetUri?: string;
        dataverseAlias: string;
        dataverseAPIKey: string;
    };
}

//#region Plugins and services
const { t } = useI18n();
const opensilex = inject<OpenSilexVuePlugin>("$opensilex")!;
const dataverseService = opensilex.getService<DataverseService>("opensilex-dataverse.DataverseService");
//#endregion

//#region Template refs
const modalRef = useTemplateRef<InstanceType<typeof Modal>>("modalRef");
const formRef = useTemplateRef<InstanceType<typeof NForm>>("formRef");
//#endregion

//#region Data and computed
const uriGenerated = ref<boolean>(true);
const experimentSelectorRefreshKey = ref<number>(0);
const datasetAvailableLanguages = ref<SelectorItem[]>([]);
const datasetAvailableMetadataLanguages = ref<SelectorItem[]>([]);
const rechercheDataGouvBasePath = ref<string>("");
const createdDatasetUri = ref<string>("");

const helpMessageAPIToken = computed<string>(() =>
    t("DatasetForm.dataverseAPIKey-help", {
        rechercheDataGouvAnchor: rechercheDataGouvBasePath.value
    })
);

const rules: FormRules = {
    "description.experiment": requiredTrimmed("DatasetForm.experiment"),
    "description.title": requiredTrimmed("DatasetForm.title"),
    "description.productionDate": requiredTrimmed("DatasetForm.productionDate"),
    "description.authors": requiredNotEmpty("DatasetForm.authors"),
    "description.contacts": requiredNotEmpty("DatasetForm.contacts"),
    "description.datasetLanguage": requiredTrimmed("DatasetForm.datasetLanguage"),
    "description.datasetMetadataLanguage": requiredTrimmed("DatasetForm.datasetMetadataLanguage"),
    "description.dataverseAlias": requiredTrimmed("DatasetForm.dataverseAlias"),
    "description.dataverseAPIKey": requiredTrimmed("DatasetForm.dataverseAPIKey"),
    "description.datasetUri": {
        validator: (_rule, value: string | undefined): boolean =>
            uriGenerated.value || !!value?.trim(),
        message: t("validations.required_if", { _field_: t("DatasetForm.uri") }),
        trigger: ["input", "blur"]
    }
};

const { form, formTitle, hide, submit, showCreateForm } = useModalFormLogic<DatasetFormModel>({
    modalRef,
    nFormRef: formRef,
    getEmptyForm,
    create,
    update: create,
    reset,
    props,
    emit,
    get successMessage(): string {
        return t("DatasetList.success-message", { datasetDraftURI: createdDatasetUri.value });
    },
    overrideSuccessMessage: true
});
//#endregion

//#region Hooks
onMounted(async (): Promise<void> => {
    await Promise.all([
        loadDatasetLanguages(),
        loadDatasetMetadataLanguages(),
        loadRechercheDataGouvBasePath()
    ]);
});
//#endregion

//#region Methods
async function loadDatasetLanguages(): Promise<void> {
    try {
        const response: HttpResponse<OpenSilexResponse<Record<string, string>>> =
            await dataverseService.availableDatasetLanguages();
        datasetAvailableLanguages.value = Object.entries(response.response.result)
            .map(([id, label]) => ({ id, label }));
    } catch (error: unknown) {
        opensilex.errorHandler(error);
    }
}

async function loadDatasetMetadataLanguages(): Promise<void> {
    try {
        const response: HttpResponse<OpenSilexResponse<Record<string, string>>> =
            await dataverseService.availableDatasetMetadataLanguages();
        datasetAvailableMetadataLanguages.value = Object.entries(response.response.result)
            .map(([id, label]) => ({ id, label }));
    } catch (error: unknown) {
        opensilex.errorHandler(error);
    }
}

async function loadRechercheDataGouvBasePath(): Promise<void> {
    try {
        const response: HttpResponse<OpenSilexResponse<string>> =
            await dataverseService.rechercheDataGouvBasePath();
        rechercheDataGouvBasePath.value = response.response.result;
    } catch (error: unknown) {
        opensilex.errorHandler(error);
    }
}

function getEmptyForm(): DatasetFormModel {
    return {
        description: {
            experiment: undefined,
            title: "",
            authors: [],
            contacts: [],
            datasetLanguage: undefined,
            datasetMetadataLanguage: undefined,
            deprecated: undefined,
            productionDate: null,
            datasetUri: undefined,
            dataverseAlias: "",
            dataverseAPIKey: ""
        }
    };
}

function reset(): void {
    uriGenerated.value = true;
    createdDatasetUri.value = "";
    experimentSelectorRefreshKey.value += 1;
}

async function create(formData: DatasetFormModel): Promise<HttpResponse<OpenSilexResponse<string>> | undefined> {
    const description = formData.description;
    try {
        const response = await dataverseService.createDataset(
            description.experiment!,
            description.title,
            description.authors,
            description.contacts,
            description.datasetLanguage!,
            description.datasetMetadataLanguage!,
            OesoDataverse.RECHERCHE_DATA_GOUV_DATASET_TYPE_URI,
            description.productionDate ?? undefined,
            uriGenerated.value ? undefined : description.datasetUri,
            description.deprecated,
            undefined,
            description.dataverseAlias,
            description.dataverseAPIKey
        );
        createdDatasetUri.value = response.response.result;
        return response;
    } catch (error: unknown) {
        if ((error as { status?: number }).status === 409) {
            opensilex.errorHandler(error, t("DatasetForm.error.document-already-exists"));
            return undefined;
        }
        throw error;
    }
}
//#endregion
//#endregion

defineExpose({
    showCreateForm
});
</script>

<style scoped lang="scss">
.person-selector {
    width: 100%;
}
</style>