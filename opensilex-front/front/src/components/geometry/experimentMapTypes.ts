/**
 * Kinds of elements drawn on the experiment map.
 */
export enum MapItemKind {
    SCIENTIFIC_OBJECT = 'scientificObject',
    AREA = 'area',
    DEVICE = 'device'
}

/**
 * Properties set on each OpenLayers feature of the experiment map (read with `feature.getProperties()`).
 */
export interface MapItemProperties {
    uri: string;
    name: string;
    /** URI of the type of the element */
    rdfType: string;
    /** Label of the type, when the API gives it */
    rdfTypeName?: string;
    kind: MapItemKind;
    /** URI of the Move event that gives the position of a device, to show this position in the details */
    moveEvent?: string;
}
