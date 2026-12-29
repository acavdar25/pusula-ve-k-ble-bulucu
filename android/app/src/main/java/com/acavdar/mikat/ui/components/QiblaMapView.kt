package com.acavdar.mikat.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.SatelliteAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.acavdar.mikat.core.QiblaMath
import com.acavdar.mikat.ui.theme.LocalMikatColors
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Bulunduğunuz noktadan Kâbe'ye uzanan gerçek büyük daire (great-circle) Kıble hattını
 * uydu/sokak haritası üzerinde çizen ve 1.5 km içindeki camileri işaretleyen harita görünümü.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun QiblaMapSection(
    lat: Double,
    lng: Double,
    qiblaBearing: Double,
    kaabaDistanceKm: Double,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme
    var satelliteMode by remember { mutableStateOf(true) }

    val mapHtml = remember(lat, lng, satelliteMode) {
        buildQiblaLeafletHtml(lat, lng, satelliteMode)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, extras.border),
            modifier = Modifier
                .fillMaxWidth()
                .height(350.dp)
                .clip(RoundedCornerShape(16.dp))
        ) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        webViewClient = WebViewClient()
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        loadDataWithBaseURL("https://openstreetmap.org/", mapHtml, "text/html", "UTF-8", null)
                    }
                },
                update = { webView ->
                    webView.loadDataWithBaseURL("https://openstreetmap.org/", mapHtml, "text/html", "UTF-8", null)
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { satelliteMode = !satelliteMode },
                shape = CircleShape,
                border = BorderStroke(1.dp, extras.border),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.SatelliteAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (satelliteMode) "Sokak Haritası" else "Uydu Görünümü", fontSize = 12.sp)
            }

            Button(
                onClick = {
                    val uri = Uri.parse(
                        String.format(Locale.US, "geo:%.5f,%.5f?q=cami", lat, lng)
                    )
                    val intent = Intent(Intent.ACTION_VIEW, uri)
                    runCatching { context.startActivity(intent) }
                },
                shape = CircleShape,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Mosque, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Yakındaki Camiler", fontSize = 12.sp)
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = extras.brassSoft
        ) {
            Text(
                text = "Altın çizgi bulunduğunuz binadan Kâbe’ye (%.1f° • %,d km) giden gerçek büyük daire hattını gösterir. Pusuladan emin olmak için evinizin/sokağınızın duvarlarını çizgiyle karşılaştırabilirsiniz."
                    .format(Locale("tr", "TR"), qiblaBearing, kaabaDistanceKm.roundToInt()),
                fontSize = 12.sp,
                color = cs.onSurface,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

private fun buildQiblaLeafletHtml(lat: Double, lng: Double, satellite: Boolean): String {
    val latS = String.format(Locale.US, "%.6f", lat)
    val lngS = String.format(Locale.US, "%.6f", lng)
    val kLat = String.format(Locale.US, "%.6f", QiblaMath.KAABA_LAT)
    val kLng = String.format(Locale.US, "%.6f", QiblaMath.KAABA_LNG)
    val tileUrl = if (satellite) {
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"
    } else {
        "https://tile.openstreetmap.org/{z}/{x}/{y}.png"
    }

    return """
<!DOCTYPE html>
<html>
<head>
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
<style>
  html, body, #map { margin:0; padding:0; width:100%; height:100%; background:#153d34; font-family:sans-serif; }
  .badge { position:fixed; bottom:8px; left:8px; z-index:999; background:rgba(21,61,52,0.88); color:#f6e2a5;
           padding:5px 10px; border-radius:99px; font-size:11px; font-weight:600; border:1px solid rgba(243,208,120,0.4); }
</style>
</head>
<body>
<div id="map"></div>
<div id="mosque-status" class="badge">Kıble hattı çizildi • Camiler aranıyor...</div>
<script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
<script>
  const lat1 = $latS, lng1 = $lngS;
  const lat2 = $kLat, lng2 = $kLng;
  const map = L.map('map', { zoomControl: true, attributionControl: false }).setView([lat1, lng1], 17);
  L.tileLayer('$tileUrl', { maxZoom: 19 }).addTo(map);

  // Büyük daire (Great-Circle) ara noktaları
  function geodesicPoints(aLat, aLng, bLat, bLng, steps) {
    const D = Math.PI / 180, R = 180 / Math.PI;
    const p1 = aLat*D, l1 = aLng*D, p2 = bLat*D, l2 = bLng*D;
    const d = 2 * Math.asin(Math.sqrt(Math.sin((p2-p1)/2)**2 + Math.cos(p1)*Math.cos(p2)*Math.sin((l2-l1)/2)**2));
    if (d < 1e-6) return [[aLat, aLng], [bLat, bLng]];
    const pts = [];
    for (let i = 0; i <= steps; i++) {
      const f = i / steps;
      const A = Math.sin((1-f)*d) / Math.sin(d);
      const B = Math.sin(f*d) / Math.sin(d);
      const x = A*Math.cos(p1)*Math.cos(l1) + B*Math.cos(p2)*Math.cos(l2);
      const y = A*Math.cos(p1)*Math.sin(l1) + B*Math.cos(p2)*Math.sin(l2);
      const z = A*Math.sin(p1) + B*Math.sin(p2);
      pts.push([Math.atan2(z, Math.sqrt(x*x+y*y))*R, Math.atan2(y, x)*R]);
    }
    return pts;
  }

  const linePts = geodesicPoints(lat1, lng1, lat2, lng2, 64);
  L.polyline(linePts, { color: '#f3d078', weight: 4, opacity: 0.95 }).addTo(map);
  L.polyline(linePts, { color: '#1d5447', weight: 7, opacity: 0.35 }).addTo(map);

  L.circleMarker([lat1, lng1], { radius: 8, color: '#ffffff', fillColor: '#1d5447', fillOpacity: 1, weight: 2.5 })
    .addTo(map).bindPopup('<b>Konumunuz</b>');

  L.circleMarker([lat2, lng2], { radius: 8, color: '#f3d078', fillColor: '#181b1a', fillOpacity: 1, weight: 2.5 })
    .addTo(map).bindPopup('<b>Kâbe-i Muazzama</b>');

  // OpenStreetMap Overpass API ile 1.5 km çevredeki camileri getir
  const query = '[out:json][timeout:6];(node["amenity"="place_of_worship"]["religion"="muslim"](around:1500,' + lat1 + ',' + lng1 + ');way["amenity"="place_of_worship"]["religion"="muslim"](around:1500,' + lat1 + ',' + lng1 + '););out center 18;';
  fetch('https://overpass-api.de/api/interpreter?data=' + encodeURIComponent(query))
    .then(r => r.json())
    .then(data => {
      const els = data.elements || [];
      let count = 0;
      for (const el of els) {
        const mLat = el.lat || (el.center && el.center.lat);
        const mLng = el.lon || (el.center && el.center.lon);
        if (!mLat || !mLng) continue;
        count++;
        const name = (el.tags && el.tags.name) ? el.tags.name : 'Cami';
        const dLat = (mLat - lat1) * 111320;
        const dLng = (mLng - lng1) * 111320 * Math.cos(lat1 * Math.PI / 180);
        const distM = Math.round(Math.hypot(dLat, dLng));
        L.circleMarker([mLat, mLng], { radius: 6, color: '#ffffff', fillColor: '#2ea06f', fillOpacity: 0.95, weight: 1.8 })
          .addTo(map).bindPopup('<b>' + name + '</b><br/>~' + distM + ' m');
      }
      document.getElementById('mosque-status').textContent = count > 0
        ? 'Kıble hattı • ' + count + ' yakın cami işaretlendi'
        : 'Kıble hattı çizildi (altın çizgi Kâbe yönüdür)';
    })
    .catch(() => {
      document.getElementById('mosque-status').textContent = 'Kıble hattı çizildi (altın çizgi Kâbe yönüdür)';
    });
</script>
</body>
</html>
    """.trimIndent()
}
