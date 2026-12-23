import {inject} from "vue";
import type OpenSilexVuePlugin from "@/models/OpenSilexVuePlugin";
import type {OntologyService} from "opensilex-core/api/ontology.service";
import type {NamedResourceDTO, URITypesDTO} from "opensilex-core/index";
import type {UriLinkDescription} from "@/components/common/views/UriListView.vue";

/**
 * Builds everything a UriLink or a UriListView needs (label and in-app path) from a simple list of URIs.
 */
export default function useUriLinks() {
    //#region Plugins & services
    const $opensilex: OpenSilexVuePlugin = inject<OpenSilexVuePlugin>("$opensilex")!;
    const ontologyService: OntologyService = $opensilex.getService<OntologyService>("opensilex.OntologyService");
    //#endregion

    //#region Methods
    /**
     * Loads the labels and the types of all the given URIs with one request each, and builds the link of each URI.
     *
     * A URI without a label is displayed as is. A URI whose types match no page of the application
     * gets no `to`, so UriLink falls back to its behaviour for external URIs. If a request fails, the error is
     * displayed and the links are built without the missing information: the returned promise never rejects.
     *
     * @param uris the URIs to build links for, duplicates are allowed
     * @param experiment URI of the experiment in which the links are displayed, if there is one. It is used to find the
     * labels, and to open the detail pages in this experiment.
     * @return the link of each URI, by URI as written in the `uris` parameter
     */
    async function loadUriLinks(
        uris: string[],
        experiment?: string
    ): Promise<Map<string, UriLinkDescription>> {
        const uniqueUris: string[] = [...new Set(uris)];
        if (uniqueUris.length === 0) {
            return new Map();
        }

        const [labels, types] = await Promise.all([
            ontologyService.getURILabelsList(uniqueUris, experiment, true)
                .then((http) => http.response.result)
                .catch((error): NamedResourceDTO[] => {
                    $opensilex.errorHandler(error);
                    return [];
                }),
            ontologyService.getURITypes(uniqueUris)
                .then((http) => http.response.result)
                .catch((error): URITypesDTO[] => {
                    $opensilex.errorHandler(error);
                    return [];
                })
        ]);

        // The API may return a short URI for a long one, so both sides are compared in their short form
        const labelByUri = new Map(labels.map((label) => [$opensilex.getShortUri(label.uri), label.name]));
        const typesByUri = new Map(types.map((type) => [$opensilex.getShortUri(type.uri), type.rdf_types]));

        return new Map(uniqueUris.map((uri) => {
            const shortUri: string = $opensilex.getShortUri(uri);
            const path: string = getPath(uri, typesByUri.get(shortUri) ?? [], experiment);
            return [uri, {
                uri,
                value: labelByUri.get(shortUri) || uri,
                // A string and not {path}: vue-router ignores a query written inside `path`
                to: path || undefined
            }];
        }));
    }

    /**
     * Returns the in-app path of a URI from its types, or an empty string if there is none. Entities, characteristics,
     * methods, units and groups of variables have no detail page: they are opened in their tab of the variables page.
     */
    function getPath(
        uri: string,
        types: string[],
        experiment?: string
    ): string {
        const variableComponentPath: string | undefined = types
            .map((type) => $opensilex.getVariableComponentPath(type, uri))
            .find((path) => path !== null);
        return variableComponentPath
            ?? $opensilex.getTargetPath(uri, experiment, $opensilex.getPathFromUriTypes(types));
    }
    //#endregion

    return {
        loadUriLinks
    };
}
