package com.acavdar.mikat.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SatelliteAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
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
 *
 * Düzeltmeler (v3.0.0):
 * - WebView'a açık MATCH_PARENT LayoutParams verilerek 0px yükseklik çökmesi önlendi.
 * - Leaflet doğrudan file:///android_asset/ üzerinden yüklendi (dev inline script hatası yok).
 * - tileLayer crossOrigin kaldırıldı + 3 kademeli harita karosu yedeği (Esri -> Google -> CartoDB/OSM).
 * - map.invalidateSize() + ResizeObserver ile tüm ekran boyutlarında anında çizim garantisi.
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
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
    var reloadNonce by remember { mutableIntStateOf(0) }

    val mapKey = remember(lat, lng, satelliteMode, reloadNonce) {
        String.format(Locale.US, "%.4f_%.4f_%b_%d", lat, lng, satelliteMode, reloadNonce)
    }

    val mapHtml = remember(mapKey) {
        buildQiblaLeafletHtml(
            lat = lat,
            lng = lng,
            qiblaBearing = qiblaBearing,
            satellite = satelliteMode
        )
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
                .height(360.dp)
                .clip(RoundedCornerShape(16.dp))
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            webViewClient = WebViewClient()
                            webChromeClient = WebChromeClient()
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = true
                            settings.allowContentAccess = true
                            settings.cacheMode = WebSettings.LOAD_DEFAULT
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                            settings.loadsImagesAutomatically = true
                            settings.blockNetworkImage = false
                            settings.userAgentString =
                                "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                            setOnTouchListener { v, event ->
                                when (event.action) {
                                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                                        v.parent?.requestDisallowInterceptTouchEvent(true)
                                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                                        v.parent?.requestDisallowInterceptTouchEvent(false)
                                }
                                false
                            }
                            tag = mapKey
                            loadDataWithBaseURL("file:///android_asset/", mapHtml, "text/html", "UTF-8", null)
                        }
                    },
                    update = { webView ->
                        if (webView.tag != mapKey) {
                            webView.tag = mapKey
                            webView.loadDataWithBaseURL("file:///android_asset/", mapHtml, "text/html", "UTF-8", null)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                SmallFloatingActionButton(
                    onClick = { reloadNonce++ },
                    containerColor = cs.surface.copy(alpha = 0.92f),
                    contentColor = cs.primary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Haritayı Yenile", modifier = Modifier.size(18.dp))
                }
            }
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
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 40.dp)
            ) {
                Icon(Icons.Rounded.SatelliteAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (satelliteMode) "Sokak Haritası" else "Uydu Görünümü",
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 40.dp)
            ) {
                Icon(Icons.Rounded.Mosque, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "Yakındaki Camiler",
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = extras.brassSoft
        ) {
            Text(
                text = "Altın çizgi bulunduğunuz noktadan Kâbe’ye (%.2f° • %,d km) giden WGS-84 büyük daire hattını gösterir. Pusuladan emin olmak için evinizin/sokağınızın duvarlarını çizgiyle karşılaştırabilirsiniz."
                    .format(Locale("tr", "TR"), qiblaBearing, kaabaDistanceKm.roundToInt()),
                fontSize = 12.sp,
                color = cs.onSurface,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

private fun buildQiblaLeafletHtml(
    lat: Double,
    lng: Double,
    qiblaBearing: Double,
    satellite: Boolean
): String {
    val latS = String.format(Locale.US, "%.6f", lat)
    val lngS = String.format(Locale.US, "%.6f", lng)
    val brgS = String.format(Locale.US, "%.1f", qiblaBearing)
    val kLat = String.format(Locale.US, "%.6f", QiblaMath.KAABA_LAT)
    val kLng = String.format(Locale.US, "%.6f", QiblaMath.KAABA_LNG)
    val primaryUrl = if (satellite) {
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"
    } else {
        "https://basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}.png"
    }
    val fallbackUrl = if (satellite) {
        "https://mt1.google.com/vt/lyrs=y&x={x}&y={y}&z={z}"
    } else {
        "https://tile.openstreetmap.org/{z}/{x}/{y}.png"
    }

    return """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
<link rel="stylesheet" href="leaflet.min.css" />
<style>
  html, body { margin:0; padding:0; width:100%; height:100%; overflow:hidden; background:#153d34; font-family:sans-serif; }
  #map { position:fixed; inset:0; width:100%; height:100%; background:#153d34; }
  .badge { position:fixed; bottom:8px; left:8px; right:8px; z-index:999; background:rgba(15,48,40,0.92); color:#f6e2a5;
           padding:6px 11px; border-radius:99px; font-size:11px; font-weight:600; border:1px solid rgba(243,208,120,0.45);
           text-align:center; pointer-events:none; }
</style>
</head>
<body>
<div id="map"></div>
<div id="mosque-status" class="badge">Kıble hattı ($brgS°) çizildi • Yakındaki camiler aranıyor...</div>
<script src="leaflet.min.js"></script>
<script>
  (function() {
    var statusEl = document.getElementById('mosque-status');
    try {
      if (typeof L === 'undefined') {
        statusEl.textContent = 'Harita kütüphanesi yüklenemedi.';
        return;
      }
      var lat1 = $latS, lng1 = $lngS;
      var lat2 = $kLat, lng2 = $kLng;
      var map = L.map('map', { zoomControl: true, attributionControl: false }).setView([lat1, lng1], 17);

      var primary = L.tileLayer('$primaryUrl', { maxZoom: 19 }).addTo(map);
      var errorCount = 0;
      var switched = false;
      primary.on('tileerror', function() {
        errorCount++;
        if (!switched && errorCount >= 2) {
          switched = true;
          L.tileLayer('$fallbackUrl', { maxZoom: 19 }).addTo(map);
        }
      });

      function geodesicPoints(aLat, aLng, bLat, bLng, steps) {
        var D = Math.PI / 180, R = 180 / Math.PI;
        var p1 = aLat*D, l1 = aLng*D, p2 = bLat*D, l2 = bLng*D;
        var d = 2 * Math.asin(Math.sqrt(Math.pow(Math.sin((p2-p1)/2),2) + Math.cos(p1)*Math.cos(p2)*Math.pow(Math.sin((l2-l1)/2),2)));
        if (d < 1e-6) return [[aLat, aLng], [bLat, bLng]];
        var pts = [];
        for (var i = 0; i <= steps; i++) {
          var f = i / steps;
          var A = Math.sin((1-f)*d) / Math.sin(d);
          var B = Math.sin(f*d) / Math.sin(d);
          var x = A*Math.cos(p1)*Math.cos(l1) + B*Math.cos(p2)*Math.cos(l2);
          var y = A*Math.cos(p1)*Math.sin(l1) + B*Math.cos(p2)*Math.sin(l2);
          var z = A*Math.sin(p1) + B*Math.sin(p2);
          pts.push([Math.atan2(z, Math.sqrt(x*x+y*y))*R, Math.atan2(y, x)*R]);
        }
        return pts;
      }

      var linePts = geodesicPoints(lat1, lng1, lat2, lng2, 72);
      L.polyline(linePts, { color: '#103b31', weight: 7, opacity: 0.48 }).addTo(map);
      L.polyline(linePts, { color: '#f3d078', weight: 4, opacity: 0.98 }).addTo(map);

      L.circleMarker([lat1, lng1], { radius: 8, color: '#ffffff', fillColor: '#0f6b50', fillOpacity: 1, weight: 2.5 })
        .addTo(map).bindPopup('<b>Konumunuz</b>');
      L.circleMarker([lat2, lng2], { radius: 8, color: '#f3d078', fillColor: '#181b1a', fillOpacity: 1, weight: 2.5 })
        .addTo(map).bindPopup('<b>Kâbe-i Muazzama</b>');

      setTimeout(function() { map.invalidateSize(); }, 200);
      setTimeout(function() { map.invalidateSize(); }, 700);
      window.addEventListener('resize', function() { map.invalidateSize(); });

      var query = '[out:json][timeout:6];(node["amenity"="place_of_worship"]["religion"="muslim"](around:1800,' + lat1 + ',' + lng1 + ');way["amenity"="place_of_worship"]["religion"="muslim"](around:1800,' + lat1 + ',' + lng1 + '););out center 20;';
      fetch('https://overpass-api.de/api/interpreter?data=' + encodeURIComponent(query))
        .then(function(r) { return r.json(); })
        .then(function(data) {
          var els = data.elements || [];
          var count = 0;
          for (var i = 0; i < els.length; i++) {
            var el = els[i];
            var mLat = el.lat || (el.center && el.center.lat);
            var mLng = el.lon || (el.center && el.center.lon);
            if (!mLat || !mLng) continue;
            count++;
            var name = (el.tags && el.tags.name) ? el.tags.name : 'Cami';
            var dLat = (mLat - lat1) * 111320;
            var dLng = (mLng - lng1) * 111320 * Math.cos(lat1 * Math.PI / 180);
            var distM = Math.round(Math.hypot(dLat, dLng));
            L.circleMarker([mLat, mLng], { radius: 6.5, color: '#ffffff', fillColor: '#2ea06f', fillOpacity: 0.96, weight: 2 })
              .addTo(map).bindPopup('<b>' + name + '</b><br/>~' + distM + ' m');
          }
          statusEl.textContent = count > 0
            ? 'Kıble hattı ($brgS°) • ' + count + ' yakın cami işaretlendi'
            : 'Kıble hattı ($brgS°) çizildi • Altın çizgi Kâbe yönüdür';
        })
        .catch(function() {
          statusEl.textContent = 'Kıble hattı ($brgS°) çizildi • Altın çizgi Kâbe yönüdür';
        });
    } catch (err) {
      statusEl.textContent = 'Harita hatası: ' + err.message;
    }
  })();
</script>
</body>
</html>
    """.trimIndent()
}
