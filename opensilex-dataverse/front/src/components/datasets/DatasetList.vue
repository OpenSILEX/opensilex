<template>
    <div>
        <PageHeader
            :hasIcon="false"
            :hasImage="true"
            :imageSrc="rechercheDataGouvLogo"
            title="component.menu.publication.dataverse.label"
            description="component.menu.publication.dataverse.description"
            class="detail-element-header"
        />

        <PageActions v-if="canModify" class="dataset-actions">
            <div class="dataset-action-buttons">
                <HelpButton :small="true" class="helpButton" label="DatasetList.help-button" @click="helpModal?.show()" />
                <CreateButton label="DatasetList.add" @click="datasetForm?.showCreateForm()" />
            </div>
            <span class="d-inline-flex align-items-center gap-2 mb-3 me-3">
                <img :src="opensilex.getResourceURI('images/construction.png')" alt="" class="wip-icon" />
                <span>{{ t("DatasetList.betaText") }}</span>
            </span>
        </PageActions>

        <PageContent>
            <n-layout has-sider>
                <SearchFiltersSidebar
                    v-model:filtersCollapsed="filtersCollapsed"
                    :activeFiltersCount="activeFiltersCount"
                    @refresh="refresh"
                    @reset="resetFilters"
                >
                    <n-form-item class="compact-form-item">
                        <n-input
                            v-model:value="filters.title"
                            clearable
                            :placeholder="t('DatasetList.filter.title-placeholder')"
                            @keydown.enter.prevent="refresh"
                        />
                    </n-form-item>

                    <n-collapse>
                        <n-collapse-item :title="t('component.common.advanced-search-title')" name="advanced">
                            <n-form-item class="compact-form-item">
                                <ExperimentSelector
                                    v-model:experiments="filters.experiment"
                                    label="DatasetList.filter.experiment"
                                    :placeholder="t('DatasetList.filter.experiment-placeholder')"
                                    @handlingEnterKey="refresh"
                                />
                            </n-form-item>
                            <n-form-item class="compact-form-item">
                                <PersonSelector
                                    class="person-selector"
                                    v-model:persons="filters.authors"
                                    label="DatasetList.filter.author"
                                />
                            </n-form-item>
                            <n-form-item class="compact-form-item">
                                <CheckboxForm
                                    v-model:value="filters.deprecated"
                                    title="DatasetList.filter.deprecated"
                                />
                            </n-form-item>
                        </n-collapse-item>
                    </n-collapse>
                </SearchFiltersSidebar>

                <n-layout-content>
                    <TableAsyncView
                        ref="tableRef"
                        :fields="fields"
                        :searchMethod="searchDatasets"
                        :fieldKeyToSortableModelLabelMap="{ uri: 'title' }"
                        defaultSortBy="title"
                    >
                        <template #cell(uri)="{ data }">
                            <UriLink
                                :to="{ path: '/document/details/' + encodeURIComponent(data.item.uri) }"
                                :uri="data.item.uri"
                                :value="data.item.title"
                            />
                        </template>

                        <template #cell(experiment)="{ data }">
                            <UriLink
                                v-if="data.item.targets?.[0]"
                                :to="{ path: '/experiment/details/' + encodeURIComponent(data.item.targets[0]) }"
                                :uri="data.item.targets[0]"
                                :value="experimentMap.get(data.item.targets[0]) ?? data.item.targets[0]"
                            />
                        </template>

                        <template #cell(authors)="{ data }">
                            <span v-for="(author, index) in data.item.authors || []" :key="author">
                                <PersonContact :personContact="authorMap.get(author)" />
                                <span v-if="index + 1 < (data.item.authors || []).length">, </span>
                            </span>
                        </template>

                        <template #cell(date)="{ data }">
                            {{ data.item.date }}
                        </template>

                        <template #cell(actions)="{ data }">
                            <n-button-group size="small">
                                <DeprecatedButton
                                    v-if="canModify"
                                    :deprecated="data.item.deprecated"
                                    :disabled="pendingDeprecations.has(data.item.uri)"
                                    :small="true"
                                    @click="deprecatedDocument(data.item.uri)"
                                />
                                <OButton
                                    v-if="data.item.source"
                                    :small="true"
                                    icon="bi-link-45deg"
                                    :label="t('DatasetList.browseSource')"
                                    variant="outline-info"
                                    @click="openLink(data.item.source)"
                                />
                            </n-button-group>
                        </template>
                    </TableAsyncView>
                </n-layout-content>
            </n-layout>
        </PageContent>

        <Modal ref="helpModal" modalSize="xl" :hideHeader="true" :hideFooter="true">
            <DataverseHelp @hideBtnIsClicked="helpModal?.hide()" />
        </Modal>

        <DatasetForm
            v-if="canModify"
            :key="refreshKey"
            ref="datasetForm"
            createTitle="DatasetList.add"
            editTitle="DatasetList.add"
            @onCreate="onDatasetCreated"
        />
    </div>
</template>

<script setup lang="ts">
import { computed, inject, reactive, ref, useTemplateRef, watch } from "vue";
import { useI18n } from "vue-i18n";
import { useRouter } from "vue-router";
import {
    NButtonGroup, NCollapse, NCollapseItem, NFormItem, NInput, NLayout, NLayoutContent
} from "naive-ui";
import type { DocumentsService, DocumentGetDTO, ExperimentsService } from "opensilex-core/lib";
import type { SecurityService, PersonDTO } from "opensilex-security/lib";
import type HttpResponse from "@dataverse/lib/HttpResponse";
import type { OpenSilexResponse } from "@dataverse/lib/HttpResponse";
import OesoDataverse from "@dataverse/ontology/OesoDataverse";
import DatasetForm from "@dataverse/components/datasets/DatasetForm.vue";
import DataverseHelp from "@dataverse/components/datasets/DataverseHelp.vue";
import type OpenSilexVuePlugin from "@/models/OpenSilexVuePlugin";
import PageHeader from "@/components/layout/PageHeader.vue";
import PageActions from "@/components/layout/PageActions.vue";
import HelpButton from "@/components/common/buttons/HelpButton.vue";
import CreateButton from "@/components/common/buttons/CreateButton.vue";
import PageContent from "@/components/layout/PageContent.vue";
import SearchFiltersSidebar from "@/components/common/filters/SearchFiltersSidebar.vue";
import ExperimentSelector from "@/components/experiments/ExperimentSelector.vue";
import PersonSelector from "@/components/persons/PersonSelector.vue";
import CheckboxForm from "@/components/common/forms/CheckboxForm.vue";
import TableAsyncView from "@/components/common/views/TableAsyncView.vue";
import UriLink from "@/components/common/views/UriLink.vue";
import PersonContact from "@/components/persons/PersonContact.vue";
import DeprecatedButton from "@/components/common/buttons/DeprecatedButton.vue";
import Modal from "@/components/common/views/Modal.vue";
import OButton from "opensilex-vue-library/components/common/OButton.vue";

//#region Public
const emit = defineEmits<{
    onUpdate: [form: { description: DocumentGetDTO }]
}>();
const props = withDefaults(defineProps<{
    redirectAfterCreation?: boolean
}>(), {
    redirectAfterCreation: false
});
//#endregion

//#region Private
interface TableSearchOptions {
    orderBy: string[];
    currentPage: number;
    pageSize: number;
}

interface DatasetFilters {
    title?: string | null;
    experiment?: string;
    authors?: string;
    multiple?: string;
    deprecated: boolean;
}

//#region Plugins and services
const { t } = useI18n();
const router = useRouter();
const opensilex = inject<OpenSilexVuePlugin>("$opensilex")!;
const documentService = opensilex.getService<DocumentsService>("opensilex.DocumentsService");
const securityService = opensilex.getService<SecurityService>("opensilex.SecurityService");
const experimentsService = opensilex.getService<ExperimentsService>("opensilex.ExperimentsService");
//#endregion

//#region Template refs
const tableRef = useTemplateRef<InstanceType<typeof TableAsyncView>>("tableRef");
const datasetForm = useTemplateRef<InstanceType<typeof DatasetForm>>("datasetForm");
const helpModal = useTemplateRef<InstanceType<typeof Modal>>("helpModal");
//#endregion

//#region Data and computed
const filters = ref<DatasetFilters>({ deprecated: false });
const filtersCollapsed = ref<boolean>(true);
const refreshKey = ref<number>(0);
const experimentMap = reactive(new Map<string, string>());
const authorMap = reactive(new Map<string, PersonDTO>());
const pendingDeprecations = reactive(new Set<string>());
const rechercheDataGouvLogo: string = opensilex.getModuleFrontResourceURI(
    "opensilex-dataverse", "opensilex-dataverse", "images/logo_RDG.png"
);
const canModify = computed<boolean>(() =>
    opensilex.$store.state.user.hasCredential(
        opensilex.$store.state.credentials.CREDENTIAL_DOCUMENT_MODIFICATION_ID
    )
);
const activeFiltersCount = computed<number>(() =>
    [filters.value.title, filters.value.experiment, filters.value.authors].filter(Boolean).length
        + Number(filters.value.deprecated)
);
const fields = [
    { key: "uri", label: "DatasetList.title", sortable: true },
    { key: "experiment", label: "DatasetList.experiment", sortable: false },
    { key: "authors", label: "DatasetList.author", sortable: false },
    { key: "date", label: "DatasetList.productionDate", sortable: true },
    { key: "actions", label: "component.common.actions" }
];
//#endregion

//#region Hooks
watch(
    () => opensilex.$store.getters.language,
    () => { refreshKey.value += 1; }
);
//#endregion

//#region Event handlers
function onDatasetCreated(response: HttpResponse<OpenSilexResponse<string>>): void {
    if (props.redirectAfterCreation) {
        void router.push({ path: "/document/details/" + encodeURIComponent(response.response.result) });
    } else {
        refresh();
    }
}
//#endregion

//#region Methods
function refresh(): void {
    opensilex.updateURLParameters(filters.value);
    tableRef.value?.setPage(1);
    void tableRef.value?.refresh();
}

function resetFilters(): void {
    filters.value = { deprecated: false };
    refresh();
}

async function searchDatasets(options: TableSearchOptions): Promise<HttpResponse<OpenSilexResponse<DocumentGetDTO[]>>> {
    const response = await documentService.searchDocuments(
        OesoDataverse.RECHERCHE_DATA_GOUV_DATASET_TYPE_URI,
        filters.value.title || undefined,
        undefined,
        filters.value.experiment || undefined,
        filters.value.authors || undefined,
        undefined,
        filters.value.multiple,
        String(filters.value.deprecated),
        options.orderBy,
        options.currentPage,
        options.pageSize
    );
    const documents = response.response.result;
    const experiments = new Set(documents.flatMap(document => document.targets?.slice(0, 1) ?? []));
    const authors = new Set(documents.flatMap(document => document.authors ?? []));
    const requests: Promise<void>[] = [];

    for (const uri of experiments) {
        if (uri && !experimentMap.has(uri)) {
            requests.push(experimentsService.getExperiment(uri).then(result => {
                experimentMap.set(uri, result.response.result.name ?? uri);
            }));
        }
    }
    for (const uri of authors) {
        if (uri && !authorMap.has(uri)) {
            requests.push(securityService.getPerson(uri).then(result => {
                authorMap.set(uri, result.response.result);
            }));
        }
    }
    await Promise.all(requests);
    return response;
}

async function deprecatedDocument(uri: string): Promise<void> {
    if (pendingDeprecations.has(uri)) return;
    pendingDeprecations.add(uri);
    try {
        const response = await documentService.getDocumentMetadata(uri);
        const document = response.response.result;
        const form = {
            description: {
                uri: document.uri,
                identifier: document.identifier,
                rdf_type: document.rdf_type,
                title: document.title,
                date: document.date,
                description: document.description,
                targets: document.targets,
                authors: document.authors,
                language: document.language,
                format: document.format,
                deprecated: !document.deprecated,
                keywords: document.keywords,
                source: document.source
            }
        };
        await opensilex.uploadFileToService("/core/documents", form, null, true);
        emit("onUpdate", form);
        refresh();
    } catch (error: unknown) {
        opensilex.errorHandler(error);
    } finally {
        pendingDeprecations.delete(uri);
    }
}

function openLink(link: string): void {
    window.open(link);
}
//#endregion
//#endregion
</script>

<style scoped lang="scss">
.person-selector {
    width: 100%;
}

.dataset-actions :deep(.tabsButtons) {
    align-items: center;
}

.wip-icon {
    height: 30px;
    width: auto;
}

.dataset-action-buttons {
    display: flex;
    align-items: stretch;
    gap: 5px;
    margin-bottom: 15px;
    margin-right: 30px;
}

.helpButton {
    height: auto;
}

</style>
