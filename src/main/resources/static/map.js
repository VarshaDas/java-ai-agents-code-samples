// Map functionality for location-based unicorn pickup
let map = null;
let mapMarker = null;

function initMap() {
    if (map) return;
    map = L.map('map').setView([37.7749, -122.4194], 4); // Default: US view
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
        attribution: '&copy; OpenStreetMap contributors'
    }).addTo(map);

    map.on('click', handleMapClick);
}

async function handleMapClick(e) {
    const { lat, lng } = e.latlng;

    if (mapMarker) map.removeLayer(mapMarker);
    mapMarker = L.marker([lat, lng]).addTo(map);

    const status = document.getElementById('mapStatus');
    status.textContent = 'Looking up location...';

    // Reverse geocode using Nominatim (free, no API key)
    let locationName = `${lat.toFixed(4)}, ${lng.toFixed(4)}`;
    try {
        const res = await fetch(`https://nominatim.openstreetmap.org/reverse?lat=${lat}&lon=${lng}&format=json`);
        if (res.ok) {
            const data = await res.json();
            locationName = data.display_name?.split(',').slice(0, 3).join(',').trim() || locationName;
        }
    } catch (_) { /* fallback to coordinates */ }

    mapMarker.bindPopup(`<b>📍 ${locationName}</b><br>Click "Confirm" below`).openPopup();
    status.innerHTML = `
        <div class="flex items-center justify-between">
            <span>📍 <strong>${locationName}</strong></span>
            <button id="confirmLocationBtn"
                class="bg-indigo-500 text-white px-4 py-1.5 rounded hover:bg-indigo-600 transition text-sm font-medium">
                ✓ Confirm Pickup Here
            </button>
        </div>`;

    document.getElementById('confirmLocationBtn').addEventListener('click', () => {
        closeMap();
        // Inject as a user message and trigger the chat form
        const input = document.getElementById('userInput');
        input.value = `I'd like to pick up a unicorn at ${locationName} (coordinates: ${lat.toFixed(4)}, ${lng.toFixed(4)}). Check availability for this location.`;
        document.getElementById('chatForm').dispatchEvent(new Event('submit'));
    });
}

function openMap() {
    const overlay = document.getElementById('mapOverlay');
    overlay.classList.remove('hidden');
    // Small delay so Leaflet renders correctly after display:none -> visible
    setTimeout(() => {
        if (!map) initMap();
        else map.invalidateSize();
    }, 100);
}

function closeMap() {
    document.getElementById('mapOverlay').classList.add('hidden');
    document.getElementById('mapStatus').textContent = 'Click anywhere on the map to select a pickup location';
    if (mapMarker) {
        map.removeLayer(mapMarker);
        mapMarker = null;
    }
}

document.addEventListener('DOMContentLoaded', () => {
    document.getElementById('mapToggleBtn')?.addEventListener('click', openMap);
    document.getElementById('mapCloseBtn')?.addEventListener('click', closeMap);

    // Close on overlay background click
    document.getElementById('mapOverlay')?.addEventListener('click', (e) => {
        if (e.target.id === 'mapOverlay') closeMap();
    });

    // Close on Escape
    document.addEventListener('keydown', (e) => {
        if (e.key === 'Escape' && !document.getElementById('mapOverlay').classList.contains('hidden')) {
            closeMap();
        }
    });
});
