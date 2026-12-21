import {shallowRef, watch, type ShallowRef} from 'vue';
import type OlMap from 'ol/Map';
import type MapBrowserEvent from 'ol/MapBrowserEvent';
import type Feature from 'ol/Feature';
import type Geometry from 'ol/geom/Geometry';
import type {Pixel} from 'ol/pixel';
import type Layer from 'ol/layer/Layer';
import VectorLayer from 'ol/layer/Vector';
import VectorSource from 'ol/source/Vector';
import DragBox from 'ol/interaction/DragBox';
import {getArea} from 'ol/extent';
import {platformModifierKeyOnly, shiftKeyOnly} from 'ol/events/condition';
import type {StyleLike} from 'ol/style/Style';

type MapFeature = Feature<Geometry>;

/**
 * Options of {@link useMapSelection}.
 */
export interface MapSelectionOptions {
    /**
     * Layers whose features can be hovered and clicked. Only the features drawn at the current zoom level can be
     * hovered or clicked: a layer hidden at this zoom level (e.g. shapes replaced by clusters) gives nothing.
     */
    selectableLayers: () => VectorLayer<VectorSource<MapFeature>>[];
    /**
     * Layers whose features are drawn on top of the selectable ones and hide them from the mouse: where one of their
     * features is drawn, nothing is hovered or selected. E.g. a click on a cluster drawn over an area zooms in on the
     * cluster, without selecting the area.
     */
    blockingLayers?: () => Layer[];
    /**
     * Style of the selected features, drawn over their normal style. A style function can return no style for a
     * feature to hide it, e.g. at the zoom levels where its layer isn't drawn.
     */
    style: StyleLike;
    /**
     * Allows several selected features: Shift + click adds or removes a feature, and Ctrl + drag (Cmd + drag on
     * macOS) selects the features inside a box. Without it, a click selects one feature and replaces the previous one.
     */
    multiple?: boolean;
    /**
     * Sources searched by the box selection, when {@link multiple} is set. Every feature of these sources that
     * intersects the box is selected, even when its layer doesn't draw it at the current zoom level (e.g. objects
     * shown as clusters).
     */
    boxSources?: () => VectorSource<MapFeature>[];
}

/**
 * State returned by {@link useMapSelection}.
 */
export interface MapSelection {
    /** Feature under the mouse cursor, undefined when the cursor isn't over a selectable feature. */
    hovered: ShallowRef<MapFeature | undefined>;
    /** Selected features, in the order they were selected. Replaced (never modified in place) at each change. */
    selected: ShallowRef<MapFeature[]>;
    /** Replaces the selection, e.g. to remove a deleted feature or to select the new features after a reload. */
    setSelected: (features: MapFeature[]) => void;
}

/**
 * Handles the hover and the selection of the features of a map:
 * - hovering a selectable feature sets {@link MapSelection.hovered} and shows a pointer cursor;
 * - clicking a selectable feature selects it, the smallest one when several overlap (Shift + click adds it to the
 *   selection, or removes it, with the `multiple` option);
 * - Ctrl + drag selects the features inside the box, with the `multiple` option;
 * - clicking where there is no feature at all clears the selection. Clicking a feature that isn't selectable (e.g. a
 *   cluster) keeps the selection, so that the cluster can zoom in without losing it.
 *
 * The selected features are drawn again on a layer of their own, above the others, with the selection style. This
 * layer has no zoom limit of its own: to hide some selected features at some zoom levels (e.g. objects shown as
 * clusters), give a style function that returns no style for them.
 *
 * The listeners are added as soon as the map exists, whether it is created before or after this call.
 *
 * @param map map created by `useOlMap`
 * @param options selectable layers, selection style and multiple selection
 */
export function useMapSelection(map: ShallowRef<OlMap | undefined>, options: MapSelectionOptions): MapSelection {
    const hovered = shallowRef<MapFeature>();
    const selected = shallowRef<MapFeature[]>([]);

    /*
     * OpenLayers objects: plain constants, never reactive. A feature can belong to several sources, so the selected
     * features are added to this source without being removed from their own.
     */
    const selectionSource = new VectorSource<MapFeature>();
    const selectionLayer = new VectorLayer({source: selectionSource, style: options.style, zIndex: 100});

    /**
     * Replaces the selection: `selected`, and the features drawn by the selection layer.
     */
    function setSelected(features: MapFeature[]): void {
        selectionSource.clear(true);
        selectionSource.addFeatures(features);
        selected.value = features;
    }

    /**
     * Finds the selectable feature at a pixel. When several features overlap there (e.g. a plant inside a plot), the
     * smallest one is chosen: the one whose bounding box has the smallest area, so a point comes before a polygon.
     * Otherwise the inner feature could never be hovered or clicked, the one around it would always win.
     *
     * @returns the smallest selectable feature drawn at this pixel, or undefined when there is none or when a feature
     * of a blocking layer is drawn there
     */
    function selectableFeatureAt(olMap: OlMap, pixel: Pixel): MapFeature | undefined {
        const blockingLayers = options.blockingLayers?.() ?? [];
        if (blockingLayers.length > 0 && olMap.hasFeatureAtPixel(pixel, {layerFilter: layer => blockingLayers.includes(layer)})) {
            return undefined;
        }
        const layers: Layer[] = options.selectableLayers();
        const features = olMap.getFeaturesAtPixel(pixel, {layerFilter: layer => layers.includes(layer)}) as MapFeature[];
        let smallest: MapFeature | undefined;
        let smallestArea = Infinity;
        for (const feature of features) {
            const geometry = feature.getGeometry();
            const area = geometry ? getArea(geometry.getExtent()) : Infinity;
            if (!smallest || area < smallestArea) {
                smallest = feature;
                smallestArea = area;
            }
        }
        return smallest;
    }

    /**
     * Updates `hovered` with the selectable feature under the cursor, and the cursor shape. Ignored while the map is
     * dragged.
     */
    function onPointerMove(olMap: OlMap, event: MapBrowserEvent): void {
        if (event.dragging) {
            return;
        }
        const feature = selectableFeatureAt(olMap, event.pixel);
        if (feature !== hovered.value) {
            hovered.value = feature;
            olMap.getTargetElement().style.cursor = feature ? 'pointer' : '';
        }
    }

    /**
     * Updates `selected` after a click: see the rules in the description of {@link useMapSelection}.
     */
    function onClick(olMap: OlMap, event: MapBrowserEvent): void {
        const feature = selectableFeatureAt(olMap, event.pixel);
        if (!feature) {
            if (!olMap.hasFeatureAtPixel(event.pixel)) {
                setSelected([]);
            }
            return;
        }
        if (options.multiple && shiftKeyOnly(event)) {
            setSelected(selected.value.includes(feature)
                ? selected.value.filter(selectedFeature => selectedFeature !== feature)
                : [...selected.value, feature]);
        } else {
            setSelected([feature]);
        }
    }

    /**
     * Adds the Ctrl + drag box: starting a box clears `selected`, and releasing it sets `selected` to the features of
     * the box sources that intersect the box.
     */
    function addBoxSelection(olMap: OlMap): void {
        const dragBox = new DragBox({condition: platformModifierKeyOnly});
        dragBox.on('boxstart', () => setSelected([]));
        dragBox.on('boxend', () => {
            const extent = dragBox.getGeometry().getExtent();
            const features: MapFeature[] = [];
            for (const source of options.boxSources?.() ?? []) {
                source.forEachFeatureIntersectingExtent(extent, feature => {
                    features.push(feature);
                });
            }
            setSelected(features);
        });
        olMap.addInteraction(dragBox);
    }

    /*
     * Waits for the map instead of reading it in a mounted hook, so that the order of the calls to useOlMap and
     * useMapSelection doesn't matter. `immediate` handles a map that already exists. `listenersAdded` makes sure the
     * listeners are added only once, even if the map changes later (it becomes undefined when it is disposed).
     */
    let listenersAdded = false;
    watch(map, (olMap) => {
        if (!olMap || listenersAdded) {
            return;
        }
        listenersAdded = true;
        olMap.addLayer(selectionLayer);
        olMap.on('pointermove', event => onPointerMove(olMap, event));
        olMap.on('click', event => onClick(olMap, event));
        if (options.multiple) {
            addBoxSelection(olMap);
        }
    }, {immediate: true});

    return {hovered, selected, setSelected};
}
