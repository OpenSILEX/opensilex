import {onScopeDispose, ref, watch, type Ref, type ShallowRef} from 'vue';
import type OlMap from 'ol/Map';
import type View from 'ol/View';
import {containsExtent, createEmpty, getHeight, getWidth, type Extent} from 'ol/extent';
import {transformExtent} from 'ol/proj';
import {DATA_PROJECTION, MAP_PROJECTION} from '@/components/geometry/olMapUtils';

/** Time without map move before a reload starts, in milliseconds. */
const RELOAD_DELAY = 300;
/** Longitude and latitude limits: the extent sent to the API never goes beyond them. */
const WORLD_EXTENT: Extent = [-180, -90, 180, 90];

/**
 * Options of {@link useExtentLoading}.
 *
 * @typeParam T what {@link load} returns for an extent, e.g. the features of the areas and devices
 */
export interface ExtentLoadingOptions<T> {
    /** Zoom level from which the elements are loaded. Below it, {@link clear} is called and nothing is loaded. */
    minZoom: number;
    /**
     * Requests the elements located in an extent.
     *
     * @param extent extent to load, in longitude and latitude (EPSG:4326), larger than the visible one
     */
    load: (extent: Extent) => Promise<T>;
    /** Draws the result of {@link load}. Not called when a more recent load started in the meantime. */
    apply: (result: T) => void;
    /** Removes the drawn elements, when the map is zoomed out below {@link minZoom}. */
    clear: () => void;
}

/**
 * State returned by {@link useExtentLoading}.
 */
export interface ExtentLoading {
    /** True while a load is running, to show a small indicator on the map. */
    loading: Ref<boolean>;
    /** Loads the visible extent again now, e.g. after an element was created or updated. */
    reload: () => void;
}

/**
 * Loads the elements located around the visible part of a map, e.g. the areas and the devices, and loads them again
 * only when needed:
 * - the loaded extent is the visible one plus half of its width and height on each side, so moving or zooming in
 *   inside it loads nothing;
 * - a load starts once the map has stopped moving for {@link RELOAD_DELAY} ms;
 * - the result of a load replaces the previous elements only when it arrives, so nothing disappears while loading,
 *   and the result of a load made outdated by a more recent one is ignored;
 * - below the `minZoom` level, the elements are cleared and nothing is loaded.
 *
 * Errors are shown in a toast by the caller's `load`, and the map stays usable: the next move tries again.
 *
 * @param map map whose visible extent is followed, undefined until it is created
 * @param view view of the map
 * @param options what to load and how to draw it
 */
export function useExtentLoading<T>(
    map: ShallowRef<OlMap | undefined>,
    view: ShallowRef<View | undefined>,
    options: ExtentLoadingOptions<T>
): ExtentLoading {
    const loading = ref(false);
    /** Extent loaded by the last successful load, in map projection; undefined when nothing is loaded. */
    let loadedExtent: Extent | undefined;
    /** Number of the last load started: a result whose number is lower is outdated. */
    let lastLoadNumber = 0;
    let reloadTimer: ReturnType<typeof setTimeout> | undefined;

    /**
     * Called when the map stops moving: clears the elements below `minZoom`, otherwise schedules a load when the
     * visible extent goes out of `loadedExtent`.
     */
    function onMoveEnd() {
        clearTimeout(reloadTimer);
        if (zoom() < options.minZoom) {
            loadedExtent = undefined;
            // Ignores the loads still running
            lastLoadNumber++;
            loading.value = false;
            options.clear();
            return;
        }
        if (loadedExtent && containsExtent(loadedExtent, visibleExtent())) {
            return;
        }
        reloadTimer = setTimeout(loadVisibleExtent, RELOAD_DELAY);
    }

    /**
     * Loads the elements of the visible extent plus its margins, and updates `loading` and `loadedExtent`.
     */
    async function loadVisibleExtent() {
        if (!map.value || zoom() < options.minZoom) {
            return;
        }
        const extent = withMargins(visibleExtent());
        const loadNumber = ++lastLoadNumber;
        loading.value = true;
        try {
            const result = await options.load(clampToWorld(transformExtent(extent, MAP_PROJECTION, DATA_PROJECTION)));
            if (loadNumber !== lastLoadNumber) {
                return;
            }
            options.apply(result);
            loadedExtent = extent;
        } catch {
            // The toast is shown by options.load; loadedExtent isn't updated, so the next move tries again
        } finally {
            if (loadNumber === lastLoadNumber) {
                loading.value = false;
            }
        }
    }

    /**
     * Forgets `loadedExtent` and loads the visible extent again without waiting.
     */
    function reload() {
        clearTimeout(reloadTimer);
        loadedExtent = undefined;
        loadVisibleExtent();
    }

    /**
     * @returns the visible extent of the map, in map projection
     */
    function visibleExtent(): Extent {
        return view.value?.calculateExtent(map.value?.getSize()) ?? createEmpty();
    }

    /**
     * @returns the current zoom level of the map, 0 before the map is created
     */
    function zoom(): number {
        return view.value?.getZoom() ?? 0;
    }

    let listenerAdded = false;
    // immediate: the map may already exist when this composable is called; the flag adds the listener only once
    watch(map, (olMap) => {
        if (!olMap || listenerAdded) {
            return;
        }
        listenerAdded = true;
        olMap.on('moveend', onMoveEnd);
    }, {immediate: true});

    //onScopeDispose is like onUnmounted but for composables. This will fire when any component that uses this composable gets unMounted
    onScopeDispose(() => clearTimeout(reloadTimer));

    return {loading, reload};
}

/**
 * @returns the extent plus half of its width and height on each side
 */
function withMargins(extent: Extent): Extent {
    const marginX = getWidth(extent) / 2;
    const marginY = getHeight(extent) / 2;
    return [extent[0] - marginX, extent[1] - marginY, extent[2] + marginX, extent[3] + marginY];
}

/**
 * @returns the part of a longitude and latitude extent that is inside the valid coordinates
 */
function clampToWorld(extent: Extent): Extent {
    return [
        Math.max(extent[0], WORLD_EXTENT[0]),
        Math.max(extent[1], WORLD_EXTENT[1]),
        Math.min(extent[2], WORLD_EXTENT[2]),
        Math.min(extent[3], WORLD_EXTENT[3])
    ];
}
