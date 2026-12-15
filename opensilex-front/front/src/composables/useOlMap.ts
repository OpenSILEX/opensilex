import 'ol/ol.css';
import {markRaw, onBeforeUnmount, onMounted, shallowRef, type Ref, type ShallowRef} from 'vue';
import OlMap from 'ol/Map';
import View from 'ol/View';
import TileLayer from 'ol/layer/Tile';
import OSM from 'ol/source/OSM';
import ScaleLine from 'ol/control/ScaleLine';
import {defaults as defaultControls} from 'ol/control/defaults';

/**
 * Options of {@link useOlMap}.
 */
export interface OlMapOptions {
    /** Zoom level at creation (default 3) */
    zoom?: number;
    /** Minimum zoom level (default 2) */
    minZoom?: number;
    /** Maximum zoom level (default: the one of OpenLayers) */
    maxZoom?: number;
    /** Allows to rotate the map with Alt + Shift + drag (default true) */
    rotation?: boolean;
}

/**
 * Map and view created by {@link useOlMap}. They are set once the component is mounted.
 */
export interface OlMapContext {
    map: ShallowRef<OlMap | undefined>;
    view: ShallowRef<View | undefined>;
}

/**
 * Creates an OpenLayers map in the given element when the component is mounted, with an OpenStreetMap base layer
 * and a scale bar, and disposes of it when the component is unmounted.
 *
 * The map and the view are never made reactive (`markRaw` in a `shallowRef`): OpenLayers objects must stay out of
 * Vue's reactivity. The map is displayed in Web Mercator (EPSG:3857); data in longitude/latitude (EPSG:4326) is
 * converted when read, see `olMapUtils.ts`.
 *
 * @param target element that receives the map; it must have a height
 * @param options zoom levels and interactions
 */
export function useOlMap(target: Readonly<Ref<HTMLElement | null>>, options: OlMapOptions = {}): OlMapContext {
    const map = shallowRef<OlMap>();
    const view = shallowRef<View>();

    onMounted(() => {
        const olView = new View({
            center: [0, 0],
            zoom: options.zoom ?? 3,
            minZoom: options.minZoom ?? 2,
            maxZoom: options.maxZoom,
            enableRotation: options.rotation ?? true
        });
        view.value = markRaw(olView);
        map.value = markRaw(new OlMap({
            target: target.value ?? undefined,
            layers: [new TileLayer({source: new OSM()})],
            view: olView,
            controls: defaultControls({rotate: options.rotation ?? true}).extend([new ScaleLine()])
        }));
    });

    onBeforeUnmount(() => {
        map.value?.setTarget(undefined);
        map.value?.dispose();
        map.value = undefined;
        view.value = undefined;
    });

    return {map, view};
}
