import {inject, onScopeDispose, ref, type Ref} from "vue";
import type OpenSilexVuePlugin from "@/models/OpenSilexVuePlugin";
import type {OntologyService} from "opensilex-core/api/ontology.service";
import type {NamedResourceDTO} from "opensilex-core/index";
import type {UriLinkDescription} from "@/components/common/views/UriListView.vue";

/** Time given to the labels to load, in milliseconds, before the URIs are displayed in their place */
const LABELS_TIMEOUT: number = 5000;

/**
 * Builds everything a UriLink or a UriListView needs (label and in-app path) from a simple list of URIs.
 *
 * The labels and the types are loaded separately and displayed as they arrive, because these requests can be very long
 * on some instances. The links go through these states:
 *
 * - absent from `uriLinks` until the labels are loaded
 * - labels without a link until the types are loaded, or URIs if the labels take more than {@link LABELS_TIMEOUT}
 * - labels with their link
 *
 * @param withTypeName if true, the name of the type is added to the labels, for example "Plot 1 (Plot)"
 */
export default function useUriLinks(withTypeName: boolean = false) {
    //#region Plugins & services
    const $opensilex: OpenSilexVuePlugin = inject<OpenSilexVuePlugin>("$opensilex")!;
    const ontologyService: OntologyService = $opensilex.getService<OntologyService>("opensilex.OntologyService");
    //#endregion

    //#region Data
    /** The link of each URI given to the last call of loadUriLinks, by URI as written in this call */
    const uriLinks: Ref<Map<string, UriLinkDescription>> = ref<Map<string, UriLinkDescription>>(new Map());
    /** Number of the last call of loadUriLinks, to ignore the responses of the previous ones */
    let lastCall: number = 0;
    let labelsTimer: ReturnType<typeof setTimeout> | undefined = undefined;
    //#endregion

    //#region Hooks & watchers
    onScopeDispose(() => {
        lastCall++;
        clearTimeout(labelsTimer);
    });
    //#endregion

    //#region Methods
    /**
     * Replaces `uriLinks` with the links of the given URIs, progressively: see {@link useUriLinks} for the states of a
     * link. The labels and the types of all the URIs are loaded with one request each.
     *
     * A URI without a label is displayed as is. A URI whose types match no page of the application gets no `to`, so
     * UriLink falls back to its behaviour for external URIs. If a request fails, the error is displayed and the links
     * are built without the missing information.
     *
     * @param uris the URIs to build links for, duplicates are allowed
     * @param experiment URI of the experiment in which the links are displayed, if there is one. It is used to find the
     * labels, and to open the detail pages in this experiment.
     */
    function loadUriLinks(
        uris: string[],
        experiment?: string
    ): void {
        const call: number = ++lastCall;
        clearTimeout(labelsTimer);
        uriLinks.value = new Map();

        const uniqueUris: string[] = [...new Set(uris)];
        if (uniqueUris.length === 0) {
            return;
        }

        // By short URI, as the API may return a short URI for a long one. Undefined while loading.
        let labels: Map<string, string> | undefined = undefined;
        let types: Map<string, string[]> | undefined = undefined;

        const updateLinks = (): void => {
            if (call === lastCall) {
                uriLinks.value = new Map(uniqueUris.map((uri) => [uri, buildLink(uri, labels, types, experiment)]));
            }
        };

        labelsTimer = setTimeout(() => {
            labels ??= new Map();
            updateLinks();
        }, LABELS_TIMEOUT);

        const [labelsRequest, typesRequest] = withoutLoader(() => [
            // The API client would send null as the text "null"
            ontologyService.getURILabelsList(uniqueUris, experiment || undefined, true),
            ontologyService.getURITypes(uniqueUris)
        ] as const);

        labelsRequest
            .then((http) => {
                labels = new Map(http.response.result.map((dto) => [$opensilex.getShortUri(dto.uri), buildLabel(dto)]));
            })
            .catch((error) => {
                labels ??= new Map();
                $opensilex.errorHandler(error);
            })
            .finally(() => {
                if (call === lastCall) {
                    clearTimeout(labelsTimer);
                }
                updateLinks();
            });

        typesRequest
            .then((http) => {
                types = new Map(http.response.result.map((dto) => [$opensilex.getShortUri(dto.uri), dto.rdf_types]));
            })
            .catch((error) => {
                types = new Map();
                $opensilex.errorHandler(error);
            })
            .finally(() => {
                // Without the labels, the links stay absent until the labels arrive or their time is up
                if (labels) {
                    updateLinks();
                }
            });
    }

    /**
     * Returns the text to display for an object, with the name of its type if `withTypeName` is true.
     */
    function buildLabel(dto: NamedResourceDTO): string {
        return withTypeName && dto.name && dto.rdf_type_name ? `${dto.name} (${dto.rdf_type_name})` : dto.name;
    }

    /**
     * Builds the link of a URI from the information loaded so far.
     */
    function buildLink(
        uri: string,
        labels: Map<string, string>,
        types: Map<string, string[]> | undefined,
        experiment?: string
    ): UriLinkDescription {
        const shortUri: string = $opensilex.getShortUri(uri);
        return {
            uri,
            value: labels.get(shortUri) || uri,
            // A string and not {path}: vue-router ignores a query written inside `path`
            to: (types && getPath(uri, types.get(shortUri) ?? [], experiment)) || undefined,
            // Not even an external link while the types are loading, as it could become an in-app one
            noExternalLink: !types
        };
    }

    /**
     * Sends requests without displaying the global loader, which would cover the page until they end. The loader is
     * only read when a request is sent, so its state is restored immediately.
     */
    function withoutLoader<T>(sendRequests: () => T): T {
        const wasEnabled: boolean = $opensilex.loaderEnabled;
        $opensilex.disableLoader();
        try {
            return sendRequests();
        } finally {
            if (wasEnabled) {
                $opensilex.enableLoader();
            }
        }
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
        uriLinks,
        loadUriLinks
    };
}
