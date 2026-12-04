<template>
  <div>
    <OntologyCsvImporter
      ref="importForm"
      :baseType="$opensilex.Oeso.SCIENTIFIC_OBJECT_TYPE_URI"
      successImportMsg="component.scientificObjects.import.success-message"
      :validateCSV="validateCSV"
      :uploadCSV="uploadCSV"
      @csvImported="onCsvImported()"
    >
      <template #icon>
        <OVLIcon icon="bi#bi-bullseye" class="icon-title"/>
      </template>
      <template #help>
        <ScientificObjectImportHelp></ScientificObjectImportHelp>
      </template>
      <template #generator>
        <div class="col-12 col-md-2">
          <OVLButton
            class="mr-2 greenThemeColor"
            :small="false"
            @click="templateGenerator.show()"
            :label="t('component.common.import-files.generate-template')"
          ></OVLButton>
          <OntologyCsvTemplateGenerator
            ref="templateGenerator"
            :baseType="$opensilex.Oeso.SCIENTIFIC_OBJECT_TYPE_URI"
            templatePrefix="scientific_object"
            typePlaceholder="component.common.forms-generic-placeholders.form-type-placeholder"
            uriHelp="component.scientificObjects.help-messages.uri-help"
            :uriExample="SCIENTIFIC_OBJECT_URI_EXAMPLE"
            typeHelp="component.scientificObjects.help-messages.type-help"
            :typeExample="SCIENTIFIC_OBJECT_TYPE_EXAMPLE"
            :extraHeadersAndDescriptions="moveDescriptionGeneratorsPerMoveHeader"
          ></OntologyCsvTemplateGenerator>
        </div>
      </template>
    </OntologyCsvImporter>
  </div>
</template>

<script setup lang="ts">
import OpenSilexVuePlugin from "../../models/OpenSilexVuePlugin";
import {useStore} from "vuex";
import OntologyCsvImporter from '../ontology/csv/OntologyCsvImporter.vue';
import OntologyCsvTemplateGenerator from "../ontology/csv/OntologyCsvTemplateGenerator.vue";
import {DescriptionGeneratorInformation} from "../../components/ontology/csv/OntologyCsvTemplateGenerator.vue";
import GenerateEventTemplate from "../../components/events/form/csv/GenerateEventTemplate.vue";
import {computed, inject, ref} from "vue";
import { useI18n } from "vue-i18n";
import OVLButton from "opensilex-vue-library/components/common/OVLButton.vue";
import OVLIcon from "opensilex-vue-library/components/common/OVLIcon.vue";
import {MOVE_DESCRIPTION_GENERATOR_BY_HEADER} from "@/components/events/form/csv/EventTemplateConstants";
import ScientificObjectImportHelp from "@/components/scientificObjects/ScientificObjectImportHelp.vue";

//#region Constant values
const $opensilex = inject<OpenSilexVuePlugin>('$opensilex')!;
const $store = useStore();
const { t } = useI18n();

const moveDescriptionGeneratorsPerMoveHeader: Map<string, DescriptionGeneratorInformation> = new Map([
  ["start_date_of_Location", {propertyTranslationKey: "component.scientificObjects.geometry.startHelp", required: false, example: "component.events.start-example"}],
  ["end_date_of_Location", {propertyTranslationKey: "component.scientificObjects.geometry.endHelp", required: false, example: "component.events.start-example"}],
  ...Array.from(MOVE_DESCRIPTION_GENERATOR_BY_HEADER.entries())
]);

const SCIENTIFIC_OBJECT_URI_EXAMPLE: string = "http://opensilex.org/id/scientific-object/so-name1";
const SCIENTIFIC_OBJECT_TYPE_EXAMPLE: string = "vocabulary:Plant";
//#endregion

//#region Template refs
const importForm = ref<InstanceType<typeof OntologyCsvImporter>>(null);
const templateGenerator = ref<InstanceType<typeof OntologyCsvTemplateGenerator>>(null);
const resultModal = ref(null);
//#endregion

//#region Props
interface Props{
  experimentURI?: string
}
const props = defineProps<Props>();
//#endregion

//#region Emits
const emit = defineEmits<{
  (e: "csvImported"): void;
}>();
//#endregion

//#region Computed
const user = computed(() => {
  return $store.state.user;
});

const lang = computed(() => {
  return $store.state.lang;
});
//#endregion

//#region Reactive data
const nbLinesImported = ref(0);
//#endregion

//#region Functions
function validateCSV(csvFile: File): Promise<any> {
  return $opensilex.uploadFileToService(
    "/core/scientific_objects/import_validation",
    {
      description: {
        experiment: props.experimentURI,
      },
      file: csvFile,
    },
    null,
    null
  );
}

function uploadCSV(validationToken: string, csvFile: File): Promise<any> {
  return $opensilex.uploadFileToService(
    "/core/scientific_objects/import",
    {
      description: {
        experiment: props.experimentURI,
        validationToken: validationToken
      },
      file: csvFile,
    },
    null,
    null
  );
}
//#endregion

//#region Function calls to children
function show() {
  importForm.value.show();
}
//#endregion

//#region Event handlers
function onCsvImported() {
  emit("csvImported");
}
//#endregion

//#region Exposed to the virus
defineExpose({show});
//#endregion
</script>

<style scoped lang="scss">
</style>
