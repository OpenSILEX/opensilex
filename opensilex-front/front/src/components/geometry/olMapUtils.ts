import type OlMap from 'ol/Map';
import type View from 'ol/View';
import type {EventsKey} from 'ol/events';
import type {Coordinate} from 'ol/coordinate';
import type {Extent} from 'ol/extent';
import {boundingExtent, getCenter, isEmpty} from 'ol/extent';
import Feature, {type FeatureLike} from 'ol/Feature';
import GeoJSON from 'ol/format/GeoJSON';
import type Geometry from 'ol/geom/Geometry';
import type LineString from 'ol/geom/LineString';
import type MultiPolygon from 'ol/geom/MultiPolygon';
import Point from 'ol/geom/Point';
import type Polygon from 'ol/geom/Polygon';
import {fromExtent} from 'ol/geom/Polygon';
import VectorLayer, {type Options as VectorLayerOptions} from 'ol/layer/Vector';
import Cluster from 'ol/source/Cluster';
import {asArray, type Color} from 'ol/color';
import VectorSource from 'ol/source/Vector';
import {Circle as CircleStyle, Fill, Stroke, Style, Text} from 'ol/style';
import type {GeoJsonObject} from 'opensilex-core/index';

/**
 * Shared helpers of the OpenLayers maps (experiment map, global map). They only handle OpenLayers objects: nothing
 * here is reactive.
 */

/** Projection of the coordinates of the API: longitude/latitude (WGS 84). */
export const DATA_PROJECTION = 'EPSG:4326';
/** Projection of the map: Web Mercator, same as the OpenStreetMap tiles. (Coordinate system representing rolled out globe in meters where center is lon, lat 0)*/
export const MAP_PROJECTION = 'EPSG:3857';
/** Maximum zoom level when fitting the map to some features, so that a single point isn't zoomed in too much. */
export const FIT_MAX_ZOOM = 17;

/** Colours of a cluster dot. */
export interface ClusterColors {
    fill: string;
    stroke: string;
    /** Width of the outline (default 1) */
    strokeWidth?: number;
}

/**
 * Zoom levels or resolutions between which a layer is displayed (see the OpenLayers layer options: minimum
 * exclusive, maximum inclusive).
 */
export interface VisibilityRange {
    minZoom?: number;
    maxZoom?: number;
    minResolution?: number;
    maxResolution?: number;
}

/**
 * Reads a colour of the OpenSILEX theme, a CSS variable of the page such as `--main-color-theme`, so that the map
 * follows the theme of the instance. OpenLayers draws on a canvas and can't use CSS variables directly.
 *
 * @param variable name of the CSS variable, with its two dashes
 * @param fallback colour used when the variable isn't defined
 * @param opacity opacity of the colour, from 0 (transparent) to 1 (opaque, the default)
 * @returns the colour as an OpenLayers colour array [red, green, blue, opacity]
 */
export function themeColor(variable: string, fallback: string, opacity = 1): Color {
    const value = getComputedStyle(document.documentElement).getPropertyValue(variable).trim();
    const [red, green, blue] = asArray(value || fallback);
    return [red, green, blue, opacity];
}

const geoJsonFormat = new GeoJSON({dataProjection: DATA_PROJECTION, featureProjection: MAP_PROJECTION});

/**
 * Writes an extent of longitude and latitude as a GeoJSON polygon, e.g. to search the areas or the devices of the
 * visible part of a map.
 *
 * @param extent extent in longitude and latitude (EPSG:4326), not in map projection
 */
export function extentToGeoJson(extent: Extent): GeoJsonObject {
    return new GeoJSON().writeGeometryObject(fromExtent(extent));
}

/**
 * Reads a GeoJSON feature or geometry of the API (EPSG:4326) as an OpenLayers feature of the map (EPSG:3857).
 *
 * @param geojson GeoJSON feature or geometry
 * @param properties properties set on the feature (uri, name, type...)
 * @returns the feature, or undefined when the GeoJSON has no geometry
 */
export function readGeoJsonFeature(
    geojson: GeoJsonObject,
    properties: Record<string, unknown>
): Feature<Geometry> | undefined {
    const read = geoJsonFormat.readFeature(geojson);
    const feature = (Array.isArray(read) ? read[0] : read) as Feature<Geometry> | undefined;
    if (!feature?.getGeometry()) {
        return undefined;
    }
    feature.setProperties(properties);
    return feature;
}

/**
 * Gives a single point that represents a geometry. Clusters group features by points, so a polygon or a line must be
 * reduced to one point to be clustered; it is also the point used to fit the map to clustered features.
 *
 * - Point: the point itself.
 * - Polygon: a point inside the polygon (its centre may be outside, e.g. for an L shape).
 * - MultiPolygon: a point inside its first polygon.
 * - LineString: the middle of the line.
 * - Other geometries: the centre of their bounding box.
 */
export function representativePoint(geometry: Geometry): Coordinate {
    switch (geometry.getType()) {
        case 'Point':
            return (geometry as Point).getCoordinates();
        case 'Polygon':
            return (geometry as Polygon).getInteriorPoint().getCoordinates().slice(0, 2);
        case 'MultiPolygon':
            return (geometry as MultiPolygon).getInteriorPoints().getCoordinates()[0].slice(0, 2);
        case 'LineString':
            return (geometry as LineString).getCoordinateAt(0.5);
        default:
            return getCenter(geometry.getExtent());
    }
}

/**
 * Fits the view to an extent: the highest zoom level at which the whole extent is visible, without going beyond a
 * maximum zoom level, so that a single point or a tiny extent isn't zoomed in too much. Does nothing with an empty
 * extent.
 *
 * @param view view of the map
 * @param extent extent in the map projection
 * @param padding space to leave around the extent, in pixels: top, right, bottom, left (e.g. for an open panel)
 * @param maxZoom maximum zoom level (default {@link FIT_MAX_ZOOM})
 */
export function fitExtent(view: View, extent: Extent, padding?: number[], maxZoom = FIT_MAX_ZOOM): void {
    if (isEmpty(extent)) {
        return;
    }
    view.fit(extent, {maxZoom, padding});
}

/**
 * Fits the view so that the {@link representativePoint} of each feature is visible (used when zooming on a cluster,
 * whose features are known only by these points).
 */
export function fitFeatures(view: View, features: Feature<Geometry>[], padding?: number[]): void {
    const points = features
        .map(feature => feature.getGeometry())
        .filter((geometry): geometry is Geometry => !!geometry)
        .map(representativePoint);
    if (points.length > 0) {
        fitExtent(view, boundingExtent(points), padding);
    }
}

/**
 * Creates a layer drawing the features of a source as clusters: dots with the number of features inside. Each
 * feature counts by its {@link representativePoint}, so polygons and lines are clustered too.
 *
 * @param source features to cluster
 * @param colors colours of the dots
 * @param range zoom levels or resolutions where the clusters are displayed
 */
export function createClusterLayer(
    source: VectorSource<Feature<Geometry>>,
    colors: ClusterColors,
    range: VisibilityRange = {}
): VectorLayer<Cluster<Feature<Geometry>>> {
    const cluster = new Cluster<Feature<Geometry>>({
        distance: 25,
        source,
        geometryFunction: (feature) => {
            const geometry = feature.getGeometry();
            return geometry ? new Point(representativePoint(geometry)) : null;
        }
    });
    return new VectorLayer({
        source: cluster,
        style: clusterStyleFunction(colors),
        ...range
    });
}

/**
 * Replaces a set of layers that draw features grouped by type (one layer per type): removes the previous layers from
 * the map and from `layers`, then adds one new layer per type found in the features.
 *
 * @param map map that draws the layers
 * @param layers layers by type, emptied then filled with the new layers
 * @param features features to draw, of any type
 * @param typeOf gives the type of a feature
 * @param options options of each new layer (style, zoom levels, z-index)
 */
export function replaceLayersByType(
    map: OlMap,
    layers: Map<string, VectorLayer<VectorSource<Feature<Geometry>>>>,
    features: Feature<Geometry>[],
    typeOf: (feature: Feature<Geometry>) => string,
    options: VectorLayerOptions<VectorSource<Feature<Geometry>>> = {}
): void {
    layers.forEach(layer => map.removeLayer(layer));
    layers.clear();

    const featuresByType = new Map<string, Feature<Geometry>[]>();
    for (const feature of features) {
        const type = typeOf(feature);
        featuresByType.set(type, [...(featuresByType.get(type) ?? []), feature]);
    }
    featuresByType.forEach((typeFeatures, type) => {
        const layer = new VectorLayer({...options, source: new VectorSource({features: typeFeatures})});
        layers.set(type, layer);
        map.addLayer(layer);
    });
}

/**
 * Creates the style function of a cluster layer. Each cluster is drawn as a dot of the given colours, with the number
 * of features it groups written in white in the middle.
 *
 * OpenLayers calls the style function for every cluster at every render (each pan or zoom). To avoid creating a new
 * style object each time, the style made for a given number of features is kept and reused by every cluster grouping
 * that same number (all the clusters of 3 features share one style).
 *
 * @param colors colours of the dots
 */
export function clusterStyleFunction(colors: ClusterColors): (feature: FeatureLike) => Style {
    const cache = new Map<number, Style>();
    return (feature: FeatureLike) => {
        const size = (feature.get('features') as Feature[]).length;
        let style = cache.get(size);
        if (!style) {
            style = new Style({
                image: new CircleStyle({
                    radius: 10,
                    stroke: new Stroke({color: colors.stroke, width: colors.strokeWidth ?? 1}),
                    fill: new Fill({color: colors.fill})
                }),
                text: new Text({
                    text: size.toString(),
                    fill: new Fill({color: '#fff'})
                })
            });
            cache.set(size, style);
        }
        return style;
    };
}

/**
 * Zooms on the features of a cluster when it is clicked.
 *
 * @param map map of the cluster layer
 * @param clusterLayer layer created by {@link createClusterLayer}
 * @param padding space to leave around the features, in pixels (e.g. for an open panel)
 * @returns the key of the listener, to remove it with `unByKey`
 */
export function zoomOnClusterClick(
    map: OlMap,
    clusterLayer: VectorLayer<Cluster<Feature<Geometry>>>,
    padding?: () => number[]
): EventsKey {
    return map.on('click', (event) => {
        map.forEachFeatureAtPixel(event.pixel, (feature) => {
            const features = feature.get('features') as Feature<Geometry>[] | undefined;
            if (!features?.length) {
                return false;
            }
            fitFeatures(map.getView(), features, padding?.());
            return true;
        }, {layerFilter: (layer) => layer === clusterLayer});
    });
}
