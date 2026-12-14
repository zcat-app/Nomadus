'use strict';

function nightLayer(layer) {
  const name = layer['source-layer'];
  const paint = { ...layer.paint };
  switch (layer.type) {
    case 'background':
      paint['background-color'] = '#203645';
      break;
    case 'fill':
      paint['fill-color'] = ({
        earth: '#343e41', landcover: '#33413c', landuse: '#394442',
        water: '#203645', buildings: '#515a5c'
      })[name] || '#343e41';
      break;
    case 'line':
      if (name === 'water') paint['line-color'] = '#47748f';
      else if (name === 'boundaries') paint['line-color'] = '#a69882';
      else if (layer.id.includes('casing')) paint['line-color'] = '#414a49';
      else paint['line-color'] = layer.id.includes('highway') ? '#9e926f' : '#66706e';
      break;
    case 'symbol':
      if (!layer.layout?.['text-field']) return layer;
      Object.assign(paint, { 'text-color': '#fff8e6', 'text-halo-color': '#232b2e', 'text-halo-width': 1.7 });
      break;
    default:
      return layer;
  }
  return { ...layer, paint };
}

class LocalTiles {
  constructor(url) {
    this.url = url;
  }

  getKey() {
    return this.url;
  }

  async getBytes(offset, length, signal, expectedEtag) {
    const end = offset + length - 1;
    const response = await fetch(this.url + '/' + offset + '-' + end, { signal });
    if (!response.ok) throw new Error('Map archive returned HTTP ' + response.status);
    const header = response.headers.get('ETag');
    const etag = header && !header.startsWith('W/') ? header : undefined;
    if (expectedEtag && etag && expectedEtag !== etag) {
      throw new pmtiles.EtagMismatch('The map archive changed');
    }
    return { data: await response.arrayBuffer(), etag };
  }
}

async function startMap(event) {
  const port = event.ports[0];
  if (!port) return;
  let loaded = false;
  try {
    const config = JSON.parse(event.data);
    document.documentElement.lang = config.language;
    document.title = config.mapTitle;
    const response = await fetch('/maps/style.json');
    if (!response.ok) throw new Error('Map style unavailable');
    const style = await response.json();
    if (config.night) style.layers = style.layers.map(nightLayer);
    if (config.world) document.documentElement.style.backgroundColor = config.night ? '#203645' : '#81deea';
    if (config.world && !config.night) {
      const background = style.layers.find(layer => layer.type === 'background');
      if (background) background.paint = { ...background.paint, 'background-color': '#81deea' };
    }
    maplibregl.setWorkerUrl('/maps/vendor/map-worker.js');
    const protocol = new pmtiles.Protocol();
    protocol.add(new pmtiles.PMTiles(new LocalTiles(location.origin + '/maps/archive.pmtiles')));
    maplibregl.addProtocol('pmtiles', protocol.tile);
    const container = document.getElementById('map');
    const worldZoom = Math.log2(Math.min(container.clientWidth, container.clientHeight) / 512);
    const worldBounds = [[-179.9999, -89.99], [179.9999, 89.99]];
    const initialCamera = config.camera || (config.world
      ? { center: [0, 0], zoom: worldZoom }
      : { bounds: config.bounds, fitBoundsOptions: { padding: 12 } });
    const map = new maplibregl.Map({
      container,
      style,
      ...initialCamera,
      maxZoom: config.maxZoom,
      // Allow space beyond the Mercator poles so a portrait viewport can show
      // the entire longitude span at once. The archive's bounds still fit the camera.
      ...(config.world ? {
        minZoom: -1,
        renderWorldCopies: Boolean(config.pin)
      } : {}),
      maxBounds: config.world && !config.pin ? worldBounds : undefined,
      attributionControl: false,
      dragRotate: false,
      pitchWithRotate: false,
      touchPitch: false
    });
    map.touchZoomRotate.disableRotation();
    const canvas = map.getCanvas();
    container.style.setProperty('--pin', config.pinColor);
    container.style.setProperty('--location-pin', config.locationPinColor);
    container.style.setProperty('--pin-ink', config.pinInk);
    container.style.setProperty('--pin-surface', config.pinSurface);
    container.style.setProperty('--crosshair-ink', config.crosshairInk);
    const crosshair = document.createElement('span');
    crosshair.id = 'pin-center';
    crosshair.hidden = true;
    crosshair.setAttribute('aria-hidden', 'true');
    container.append(crosshair);
    const readoutBackdrop = typeof CSS !== 'undefined' && typeof CSS.supports === 'function'
      && CSS.supports('backdrop-filter', 'blur(2px)')
      ? document.createElement('span') : null;
    if (readoutBackdrop) {
      readoutBackdrop.id = 'readout-backdrop';
      readoutBackdrop.hidden = true;
      readoutBackdrop.setAttribute('aria-hidden', 'true');
      container.append(readoutBackdrop);
    }
    let pointMarker;
    let placing = false;

    function snapshot(center = map.getCenter()) {
      const { lng, lat } = center.wrap();
      return JSON.stringify({ center: [lng, lat], zoom: map.getZoom() });
    }

    function saveCamera() {
      port.postMessage(snapshot());
    }

    function placeReadoutBackdrop(bounds) {
      if (!readoutBackdrop) return;
      const box = bounds.split(',').map(Number);
      readoutBackdrop.hidden = box.length !== 4 || !box.every(Number.isFinite);
      if (!readoutBackdrop.hidden) {
        const [left, top, width, height] = box;
        Object.assign(readoutBackdrop.style, {left: left + 'px', top: top + 'px',
          width: width + 'px', height: height + 'px'});
      }
    }

    function updatePinViewport() {
      if (!config.compactPinViewport || !container.clientWidth || !container.clientHeight) return;
      // Frame the selected pin beside the floating menu on a narrow enlarged-text display.
      // Opening the menu itself never changes the map camera or the selected point.
      const framed = pointMarker && !placing;
      const height = container.clientHeight;
      // On short maps, keep the marker above the coordinate readout and zoom rail.
      const pinHeight = Math.max(height * .30, Math.min(height * .42, height - 181));
      const padding = {
        left: framed ? Math.round(container.clientWidth * .52) : 0,
        bottom: framed ? Math.round(height - 2 * pinHeight) : 0,
        top: 0,
        right: 0
      };
      const current = map.getPadding();
      if (current.left !== padding.left || current.bottom !== padding.bottom) {
        map.jumpTo({ center: map.getCenter(), padding });
      }
    }

    const labelLayers = style.layers.filter(layer =>
      layer.type === 'symbol' && layer.layout?.['text-field']).map(layer => layer.id);

    function visiblePlaces(request) {
      map.stop();
      const labels = [];
      const seen = new Set();
      // Query the displayed viewport; source features also include offscreen and hidden labels.
      for (const feature of map.queryRenderedFeatures({ layers: labelLayers })) {
        if (feature.geometry.type !== 'Point') continue;
        const local = feature.properties.name;
        const english = feature.properties['name:en'];
        if (typeof local !== 'string' || !local.trim()) continue;
        const name = typeof english === 'string' && english.trim() ? english : local;
        const { lng, lat } = new maplibregl.LngLat(...feature.geometry.coordinates).wrap();
        const identity = JSON.stringify([local, lng.toFixed(5), lat.toFixed(5)]);
        if (seen.has(identity)) continue;
        seen.add(identity);
        labels.push({ local: local.slice(0, 160), name: name.slice(0, 160), lon: lng, lat });
      }
      port.postMessage('visible-places:' + request + ':' + JSON.stringify({ camera: JSON.parse(snapshot()), labels }));
    }

    function marker(center, location = false) {
      pointMarker?.remove();
      pointMarker = null;
      if (config.world) {
        map.setRenderWorldCopies(Boolean(center));
        map.setMaxBounds(center ? null : worldBounds);
        // MapLibre 4.7.1 resets the latitude limit with setMaxBounds(null).
        // Keep polar space while releasing the longitude limit for a centered pin.
        if (center) map.transform.latRange = [-89.99999, 89.99999];
      }
      if (center) {
        const element = document.createElement('span');
        element.className = 'saved-pin-marker';
        if (location) element.classList.add('location-pin');
        element.setAttribute('aria-hidden', 'true');
        pointMarker = new maplibregl.Marker({ element }).setLngLat(center).addTo(map);
      }
      updatePinViewport();
    }

    function setPlacement(active) {
      placing = active;
      crosshair.hidden = !active;
      if (pointMarker) pointMarker.getElement().hidden = active;
      labelCanvas();
      updatePinViewport();
    }

    function labelCanvas() {
      canvas.setAttribute('aria-label', config.panHint.replace('%1$s', () => config.name) + (placing ? ' ' + config.placeHint : ''));
    }

    function choose(center) {
      if (!placing) return;
      const { lng, lat } = center.wrap();
      const [[west, south], [east, north]] = config.bounds;
      if (lng < west || lng > east || lat < south || lat > north) {
        port.postMessage('pin-outside');
        return;
      }
      map.stop();
      marker([lng, lat]);
      map.jumpTo({ center: [lng, lat] });
      setPlacement(false);
      port.postMessage('pin:' + snapshot(center));
    }

    if (config.pin) {
      marker(config.pin, config.locationPin);
      if (config.world && config.camera) map.jumpTo(config.camera);
    }
    setPlacement(config.placing);
    map.on('click', event => choose(event.lngLat));
    canvas.addEventListener('keydown', event => {
      if (event.key === 'Enter' && placing) {
        event.preventDefault();
        choose(map.getCenter());
      }
    });
    map.on('error', event => {
      console.error(event.error?.message || 'Map resource unavailable');
      port.postMessage(loaded ? 'partial' : 'failed');
    });
    map.once('load', () => {
      loaded = true;
      port.postMessage('ready');
      if (readoutBackdrop) port.postMessage('readout-blur');
      saveCamera();
    });
    map.on('moveend', saveCamera);
    map.on('resize', updatePinViewport);
    port.onmessage = ({ data }) => {
      if (!loaded) return;
      if (data.startsWith('visible-places:')) visiblePlaces(data.slice(15));
      else if (data.startsWith('readout-backdrop:')) placeReadoutBackdrop(data.slice(17));
      else if (data.startsWith('pin:')) marker(JSON.parse(data.slice(4)).center);
      else if (data.startsWith('location-pin:')) marker(JSON.parse(data.slice(13)).center, true);
      else if (data.startsWith('camera:')) map.jumpTo(JSON.parse(data.slice(7)));
      else if (data.startsWith('name:')) {
        config.name = data.slice(5);
        labelCanvas();
      } else if (data.startsWith('center-pin:')) {
        map.stop();
        map.jumpTo({ center: JSON.parse(data.slice(11)).center });
      } else {
        switch (data) {
          case 'zoom-in': map.zoomIn(); break;
          case 'zoom-out': map.zoomOut(); break;
          case 'drop':
            map.stop();
            port.postMessage('drop-start:' + snapshot());
            setPlacement(true);
            canvas.focus();
            break;
          case 'use-center': choose(map.getCenter()); break;
          case 'stop-drop': setPlacement(false); break;
          case 'clear-pin': marker(null); break;
          case 'save-position':
            map.stop();
            port.postMessage('save-position:' + snapshot());
            break;
        }
      }
    };
  } catch (error) {
    console.error(error);
    port.postMessage(/webgl/i.test(String(error)) ? 'graphics' : 'failed');
  }
}

window.addEventListener('message', startMap, { once: true });
