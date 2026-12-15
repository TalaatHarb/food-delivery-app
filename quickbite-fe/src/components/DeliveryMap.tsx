import { useEffect, useState } from 'react'
import { CircleMarker, MapContainer, Popup, TileLayer, useMap } from 'react-leaflet'
import 'leaflet/dist/leaflet.css'
import { useElementId } from './useElementId'
import type { DriverLocation } from '../delivery/tracking'
import { UiAlert, UiButton, UiStack } from './ui'

function FollowDriver({ latitude, longitude }: DriverLocation) {
  const map = useMap()
  useEffect(() => {
    map.panTo([latitude, longitude], { animate: false })
  }, [map, latitude, longitude])
  return null
}

export default function DeliveryMap({ id: providedId, location }: { id?: string; location: DriverLocation }) {
  const id = useElementId(providedId)
  const [tileError, setTileError] = useState(false)
  const [retry, setRetry] = useState(0)
  return (
    <UiStack gap="sm">
      {tileError && <UiAlert color="orange" role="status" title="Map tiles unavailable">
        The map background could not load. The last recorded driver coordinates remain available above.
        <UiButton id={`${id}-retry`} type="button" variant="light" onClick={() => {
          setTileError(false); setRetry(value => value + 1)
        }}>Retry map</UiButton>
      </UiAlert>}
      <div id={id} className="delivery-map" role="region" aria-label="Driver location map">
        <MapContainer center={[location.latitude, location.longitude]} zoom={14} scrollWheelZoom={false}
          className="delivery-map-canvas">
          {/* OpenStreetMap blocks tile requests without a Referer; send only the app origin. */}
          <TileLayer key={retry} url="https://tile.openstreetmap.org/{z}/{x}/{y}.png"
            referrerPolicy="strict-origin-when-cross-origin"
            eventHandlers={{ tileerror: () => setTileError(true) }}
            attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors' />
          <CircleMarker center={[location.latitude, location.longitude]} radius={10}
            pathOptions={{ color: '#9a3412', fillColor: '#c2410c', fillOpacity: 0.9 }}>
            <Popup>Driver location</Popup>
          </CircleMarker>
          <FollowDriver {...location} />
        </MapContainer>
      </div>
    </UiStack>
  )
}
