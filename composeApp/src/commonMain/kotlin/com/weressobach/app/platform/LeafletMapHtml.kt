package com.weressobach.app.platform

import com.weressobach.app.model.Venue

internal fun markerColor(type: String?): String = when (type) {
    "golf_course", "golf" -> "#2e7d32"
    "hotel" -> "#1565c0"
    "restaurant" -> "#e65100"
    "dayclub" -> "#f9a825"
    "nightclub", "nightlife" -> "#7b1fa2"
    "attraction" -> "#00838f"
    else -> "#757575"
}

internal fun buildLeafletHtml(venues: List<Venue>): String {
    val venuesWithCoords = venues.filter { it.latitude != null && it.longitude != null }
    if (venuesWithCoords.isEmpty()) {
        return "<html><body style='display:flex;align-items:center;justify-content:center;height:100%;font-family:sans-serif;color:#888;'><p>No venues with coordinates</p></body></html>"
    }

    val centerLat = venuesWithCoords.map { it.latitude!! }.average()
    val centerLng = venuesWithCoords.map { it.longitude!! }.average()

    val typeLabels = mapOf(
        "golf_course" to "Golf",
        "golf" to "Golf",
        "hotel" to "Hotel",
        "restaurant" to "Dinner",
        "dayclub" to "Dayclub",
        "nightclub" to "Club",
        "nightlife" to "Club",
        "attraction" to "Activity"
    )

    val markers = venuesWithCoords.joinToString("\n") { venue ->
        val color = markerColor(venue.type)
        val escapedName = venue.name.replace("'", "\\'").replace("\"", "&quot;")
        val escapedAddr = (venue.address ?: "").replace("'", "\\'").replace("\"", "&quot;")
        val typeLabel = typeLabels[venue.type] ?: ""
        val statusBadge = when {
            venue.selected -> """<br><span style="background:#00897b;color:#fff;padding:1px 6px;border-radius:4px;font-size:10px;">Selected</span>"""
            venue.shortlisted -> """<br><span style="background:#f9a825;color:#333;padding:1px 6px;border-radius:4px;font-size:10px;">Shortlisted</span>"""
            else -> ""
        }
        val initial = venue.name.firstOrNull()?.uppercase() ?: "?"
        """
        L.marker([${venue.latitude}, ${venue.longitude}], {
            icon: L.divIcon({
                className: '',
                html: '<div style="background:${color};width:28px;height:28px;border-radius:50%;display:flex;align-items:center;justify-content:center;color:#fff;font-size:13px;font-weight:700;box-shadow:0 2px 6px rgba(0,0,0,0.35);border:2px solid #fff;">${initial}</div>',
                iconSize: [28, 28],
                iconAnchor: [14, 14],
                popupAnchor: [0, -16]
            })
        }).addTo(map)
          .bindPopup('<div style="font-family:-apple-system,sans-serif;"><b style="font-size:13px;">${escapedName}</b><br><span style="font-size:11px;color:#888;">${typeLabel}</span><br><span style="font-size:11px;color:#666;">${escapedAddr}</span>${statusBadge}</div>', {closeButton:false});
        """.trimIndent()
    }

    return """
    <!DOCTYPE html>
    <html>
    <head>
    <meta name="viewport" content="width=device-width, initial-scale=1.0, user-scalable=no">
    <style>${LeafletBundle.css}</style>
    <style>
      * { margin: 0; padding: 0; }
      html, body, #map { width: 100%; height: 100%; }
      .leaflet-control-attribution { font-size: 9px !important; }
    </style>
    </head>
    <body>
    <div id="map"></div>
    <script>eval(atob("${LeafletBundle.jsBase64}"));</script>
    <script>
      var map = L.map('map', { zoomControl: true, attributionControl: true })
                 .setView([$centerLat, $centerLng], 12);
      L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
          attribution: '&copy; OSM',
          maxZoom: 19
      }).addTo(map);
      $markers
      var bounds = L.latLngBounds([${venuesWithCoords.joinToString(",") { "[${it.latitude},${it.longitude}]" }}]);
      map.fitBounds(bounds, { padding: [30, 30], maxZoom: 14 });
    </script>
    </body>
    </html>
    """.trimIndent()
}
