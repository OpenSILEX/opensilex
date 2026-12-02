import type { App } from "vue";
import type { OpensilexModulePlugin, OpensilexPluginOptions } from "../../../opensilex-front/front/src/models/OpensilexModulePlugin";
import { ApiServiceBinder } from "./lib";
import DatasetList from "./components/datasets/DatasetList.vue";
import DatasetForm from "./components/datasets/DatasetForm.vue";
import DataverseHelp from "./components/datasets/DataverseHelp.vue";
import fr from "./lang/dataverse-fr.json";
import en from "./lang/dataverse-en.json";

export default {
    install(_app: App, options: OpensilexPluginOptions): void {
        ApiServiceBinder.with(options.opensilexInstance.getServiceContainer());
    },
    components: {
        "opensilex-dataverse-DatasetList": DatasetList,
        "opensilex-dataverse-DatasetForm": DatasetForm,
        "opensilex-dataverse-DataverseHelp": DataverseHelp
    },
    lang: { fr, en }
} satisfies OpensilexModulePlugin;
