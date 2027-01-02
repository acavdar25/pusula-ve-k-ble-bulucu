package com.acavdar.mikat.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SatelliteAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.acavdar.mikat.core.QiblaMath
import com.acavdar.mikat.ui.theme.LocalMikatColors
import java.util.Locale
import kotlin.math.roundToInt

private data class NearestMosqueInfo(
    val name: String,
    val lat: Double,
    val lng: Double,
    val distanceMeters: Int
)

internal fun buildMosqueMapRouteUrl(
    originLat: Double,
    originLng: Double,
    destLat: Double,
    destLng: Double
): String = String.format(
    Locale.US,
    "https://www.google.com/maps/dir/?api=1&origin=%.6f,%.6f&destination=%.6f,%.6f&travelmode=walking",
    originLat,
    originLng,
    destLat,
    destLng
)

private fun openMosqueOnMap(
    context: android.content.Context,
    originLat: Double,
    originLng: Double,
    destLat: Double,
    destLng: Double,
    label: String
) {
    // dir_action=navigate KULLANMADAN: mevcut konumdan camiye yürüyüş rotasını haritada gösterir, sesli navigasyon başlatmaz
    val dirUri = Uri.parse(buildMosqueMapRouteUrl(originLat, originLng, destLat, destLng))
    val mapsIntent = Intent(Intent.ACTION_VIEW, dirUri).apply {
        setPackage("com.google.android.apps.maps")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val launchedMaps = runCatching { context.startActivity(mapsIntent); true }.getOrDefault(false)
    if (!launchedMaps) {
        val genericDirIntent = Intent(Intent.ACTION_VIEW, dirUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedGeneric = runCatching { context.startActivity(genericDirIntent); true }.getOrDefault(false)
        if (!launchedGeneric) {
            val encodedLabel = Uri.encode(label.ifBlank { "Cami" })
            val geoUri = Uri.parse(
                String.format(Locale.US, "geo:%.6f,%.6f?q=%.6f,%.6f(%s)", destLat, destLng, destLat, destLng, encodedLabel)
            )
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, geoUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}

/**
 * Bulunduğunuz noktadan Kâbe'ye uzanan gerçek büyük daire (great-circle) Kıble hattını
 * uydu/sokak haritası üzerinde çizen, en yakın camiyi özel olarak vurgulayan ve
 * işaretli bir camiye dokunulduğunda navigasyon başlatmadan haritada konumunuzdan camiyi gösteren görünüm.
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
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var nearestMosque by remember { mutableStateOf<NearestMosqueInfo?>(null) }
    val liveLat by rememberUpdatedState(lat)
    val liveLng by rememberUpdatedState(lng)

    val initialHtml = remember(reloadNonce) {
        buildQiblaLeafletHtml(
            lat = lat,
            lng = lng,
            qiblaBearing = qiblaBearing,
            satellite = satelliteMode
        )
    }

    // Harita tipini (Uydu <-> Sokak) WebView'ı sıfırlamadan Leaflet katmanı üzerinden ANINDA değiştir
    LaunchedEffect(satelliteMode, webViewRef) {
        webViewRef?.evaluateJavascript(
            "if (window.setMapMode) window.setMapMode(${if (satelliteMode) "true" else "false"});",
            null
        )
    }

    // Canlı GPS konumu değiştiğinde haritayı karartmadan yeni konuma ve Kıble hattına güncelle
    LaunchedEffect(lat, lng, qiblaBearing, webViewRef) {
        val js = String.format(
            Locale.US,
            "if (window.updateQiblaLocation) window.updateQiblaLocation(%.6f, %.6f, %.1f);",
            lat,
            lng,
            qiblaBearing
        )
        webViewRef?.evaluateJavascript(js, null)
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
                .height(355.dp)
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
                            addJavascriptInterface(
                                object {
                                    @JavascriptInterface
                                    fun openDirections(destLat: Double, destLng: Double, label: String) {
                                        post {
                                            openMosqueOnMap(ctx, liveLat, liveLng, destLat, destLng, label)
                                        }
                                    }

                                    @JavascriptInterface
                                    fun onNearestMosqueFound(destLat: Double, destLng: Double, label: String, distMeters: Int) {
                                        post {
                                            nearestMosque = NearestMosqueInfo(
                                                name = label.ifBlank { "En Yakın Cami" },
                                                lat = destLat,
                                                lng = destLng,
                                                distanceMeters = distMeters.coerceAtLeast(1)
                                            )
                                        }
                                    }
                                },
                                "AndroidMapBridge"
                            )
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    view?.evaluateJavascript(
                                        "if (window.setMapMode) window.setMapMode(${if (satelliteMode) "true" else "false"});",
                                        null
                                    )
                                }
                            }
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
                            tag = reloadNonce
                            loadDataWithBaseURL("file:///android_asset/", initialHtml, "text/html", "UTF-8", null)
                            webViewRef = this
                        }
                    },
                    update = { webView ->
                        webViewRef = webView
                        if (webView.tag != reloadNonce) {
                            webView.tag = reloadNonce
                            webView.loadDataWithBaseURL("file:///android_asset/", initialHtml, "text/html", "UTF-8", null)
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

        // En Yakın Cami Özel Vurgu & Haritada Gösterim Kartı
        nearestMosque?.let { nm ->
            val walkMin = (nm.distanceMeters / 75.0).roundToInt().coerceAtLeast(1)
            val distLabel = if (nm.distanceMeters >= 1000) {
                String.format(Locale("tr", "TR"), "%.1f km", nm.distanceMeters / 1000.0)
            } else {
                "${nm.distanceMeters} m"
            }
            Surface(
                onClick = { openMosqueOnMap(context, lat, lng, nm.lat, nm.lng, nm.name) },
                shape = RoundedCornerShape(15.dp),
                color = extras.alignedSoft,
                border = BorderStroke(1.3.dp, extras.aligned),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = extras.aligned,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Mosque, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "EN YAKIN CAMİ",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.7.sp,
                            color = extras.aligned
                        )
                        Text(
                            text = nm.name,
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "~$distLabel • Yürüyerek ~$walkMin dk",
                            fontSize = 11.5.sp,
                            color = cs.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = extras.aligned
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                        ) {
                            Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            Text("Haritada Aç", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                        }
                    }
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
                    val nm = nearestMosque
                    if (nm != null) {
                        openMosqueOnMap(context, lat, lng, nm.lat, nm.lng, nm.name)
                    } else {
                        val uri = Uri.parse(
                            String.format(Locale.US, "geo:%.5f,%.5f?q=cami", lat, lng)
                        )
                        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { context.startActivity(intent) }
                    }
                },
                shape = CircleShape,
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 40.dp)
            ) {
                Icon(Icons.Rounded.Mosque, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (nearestMosque != null) "En Yakın Cami" else "Yakındaki Camiler",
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
                text = "Altın çizgi bulunduğunuz noktadan Kâbe’ye (%.2f° • %,d km) giden WGS-84 büyük daire hattını gösterir. En yakın cami altın halkayla vurgulanır; bir camiye dokunduğunuzda navigasyon başlatılmadan konumunuzdan camiye olan rota haritada gösterilir."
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
      var lat1 = $latS, lng1 = $lngS, curBrg = '$brgS';
      var lat2 = $kLat, lng2 = $kLng;
      var map = L.map('map', { zoomControl: true, attributionControl: false }).setView([lat1, lng1], 17);

      var satSources = [
        { url: 'https://mt{s}.google.com/vt/lyrs=y&hl=tr&x={x}&y={y}&z={z}', opts: { subdomains: '0123', maxZoom: 20 } },
        { url: 'https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}', opts: { maxZoom: 19 } }
      ];
      var streetSources = [
        { url: 'https://mt{s}.google.com/vt/lyrs=m&hl=tr&x={x}&y={y}&z={z}', opts: { subdomains: '0123', maxZoom: 20 } },
        { url: 'https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}', opts: { maxZoom: 19 } },
        { url: 'https://{s}.basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}.png', opts: { subdomains: 'abcd', maxZoom: 19 } }
      ];

      var activeBaseLayer = null;
      var currentIsSat = ${if (satellite) "true" else "false"};

      function attachResilientLayer(sources, idx) {
        if (idx >= sources.length) return;
        if (activeBaseLayer) {
          map.removeLayer(activeBaseLayer);
        }
        var src = sources[idx];
        var layer = L.tileLayer(src.url, src.opts);
        var errs = 0;
        var fellBack = false;
        layer.on('tileerror', function() {
          errs++;
          if (!fellBack && errs >= 3 && idx + 1 < sources.length) {
            fellBack = true;
            attachResilientLayer(sources, idx + 1);
          }
        });
        layer.addTo(map);
        layer.bringToBack();
        activeBaseLayer = layer;
      }

      window.setMapMode = function(isSat) {
        currentIsSat = !!isSat;
        document.getElementById('map').style.background = currentIsSat ? '#153d34' : '#e8eceb';
        attachResilientLayer(currentIsSat ? satSources : streetSources, 0);
        setTimeout(function() { map.invalidateSize(); }, 80);
      };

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
      var lineShadow = L.polyline(linePts, { color: '#103b31', weight: 7, opacity: 0.48 }).addTo(map);
      var lineGold = L.polyline(linePts, { color: '#f3d078', weight: 4, opacity: 0.98 }).addTo(map);

      var userMarker = L.circleMarker([lat1, lng1], { radius: 8, color: '#ffffff', fillColor: '#0f6b50', fillOpacity: 1, weight: 2.5 })
        .addTo(map).bindPopup('<b>Konumunuz</b>');
      L.circleMarker([lat2, lng2], { radius: 8, color: '#f3d078', fillColor: '#181b1a', fillOpacity: 1, weight: 2.5 })
        .addTo(map).bindPopup('<b>Kâbe-i Muazzama</b>');

      var mosqueLayer = L.layerGroup().addTo(map);
      var lastMosqueLat = null, lastMosqueLng = null;

      function fetchMosques(cLat, cLng) {
        if (lastMosqueLat !== null && Math.hypot(cLat - lastMosqueLat, cLng - lastMosqueLng) < 0.0015) return;
        lastMosqueLat = cLat;
        lastMosqueLng = cLng;
        var query = '[out:json][timeout:8];(' +
          'node["amenity"="place_of_worship"]["religion"="muslim"](around:2500,' + cLat + ',' + cLng + ');' +
          'way["amenity"="place_of_worship"]["religion"="muslim"](around:2500,' + cLat + ',' + cLng + ');' +
          'node["building"="mosque"](around:2500,' + cLat + ',' + cLng + ');' +
          'way["building"="mosque"](around:2500,' + cLat + ',' + cLng + ');' +
          ');out center 30;';
        fetch('https://overpass-api.de/api/interpreter?data=' + encodeURIComponent(query))
          .then(function(r) { return r.json(); })
          .then(function(data) {
            mosqueLayer.clearLayers();
            var els = data.elements || [];
            var found = [];
            var seen = {};
            for (var i = 0; i < els.length; i++) {
              var el = els[i];
              var mLat = el.lat || (el.center && el.center.lat);
              var mLng = el.lon || (el.center && el.center.lon);
              if (!mLat || !mLng) continue;
              var dedupKey = mLat.toFixed(4) + '_' + mLng.toFixed(4);
              if (seen[dedupKey]) continue;
              seen[dedupKey] = true;
              var name = (el.tags && (el.tags.name || el.tags['name:tr'])) ? (el.tags.name || el.tags['name:tr']) : 'Cami';
              var dLat = (mLat - cLat) * 111320;
              var dLng = (mLng - cLng) * 111320 * Math.cos(cLat * Math.PI / 180);
              var distM = Math.max(1, Math.round(Math.hypot(dLat, dLng)));
              found.push({ lat: mLat, lng: mLng, name: name, distM: distM });
            }
            found.sort(function(a, b) { return a.distM - b.distM; });

            function fmtDist(m) {
              return m >= 1000 ? (m / 1000).toFixed(1).replace('.', ',') + ' km' : m + ' m';
            }

            if (found.length > 0) {
              var nearest = found[0];
              if (window.AndroidMapBridge && window.AndroidMapBridge.onNearestMosqueFound) {
                window.AndroidMapBridge.onNearestMosqueFound(nearest.lat, nearest.lng, nearest.name, nearest.distM);
              }
              // En yakın camiye yönlendiren kesikli zümrüt rehber çizgisi
              L.polyline([[cLat, cLng], [nearest.lat, nearest.lng]], {
                color: '#10b981',
                weight: 3.2,
                opacity: 0.9,
                dashArray: '7, 7'
              }).addTo(mosqueLayer);
            }

            for (var j = found.length - 1; j >= 0; j--) {
              (function(item, isNearest) {
                if (isNearest) {
                  // Altın parlayan dış halka
                  L.circleMarker([item.lat, item.lng], {
                    radius: 17,
                    color: '#f3d078',
                    fillColor: '#f3d078',
                    fillOpacity: 0.28,
                    weight: 2.2
                  }).addTo(mosqueLayer);
                }
                var mk = L.circleMarker([item.lat, item.lng], {
                  radius: isNearest ? 10.5 : 8,
                  color: isNearest ? '#f3d078' : '#ffffff',
                  fillColor: isNearest ? '#0f8a5f' : '#2ea06f',
                  fillOpacity: 0.98,
                  weight: isNearest ? 3 : 2
                }).addTo(mosqueLayer);

                if (isNearest) {
                  mk.bindTooltip('★ ' + item.name + ' • ' + fmtDist(item.distM), {
                    permanent: true,
                    direction: 'top',
                    offset: [0, -12]
                  });
                } else {
                  mk.bindPopup('<b>' + item.name + '</b><br/>~' + fmtDist(item.distM) + ' • Haritada açılıyor...');
                }
                mk.on('click', function() {
                  if (window.AndroidMapBridge && window.AndroidMapBridge.openDirections) {
                    window.AndroidMapBridge.openDirections(item.lat, item.lng, item.name);
                  }
                });
              })(found[j], j === 0);
            }

            statusEl.textContent = found.length > 0
              ? 'En yakın: ' + found[0].name + ' (' + fmtDist(found[0].distM) + ') • Dokun = Haritada Gör'
              : 'Kıble hattı (' + curBrg + '°) çizildi • Altın çizgi Kâbe yönüdür';
          })
          .catch(function() {
            statusEl.textContent = 'Kıble hattı (' + curBrg + '°) çizildi • Altın çizgi Kâbe yönüdür';
          });
      }

      window.updateQiblaLocation = function(nLat, nLng, nBrg) {
        if (Math.hypot(nLat - lat1, nLng - lng1) < 0.00005) return;
        lat1 = nLat;
        lng1 = nLng;
        curBrg = nBrg.toFixed(1);
        var pts = geodesicPoints(lat1, lng1, lat2, lng2, 72);
        lineShadow.setLatLngs(pts);
        lineGold.setLatLngs(pts);
        userMarker.setLatLng([lat1, lng1]);
        map.panTo([lat1, lng1]);
        statusEl.textContent = 'Kıble hattı (' + curBrg + '°) güncellendi';
        fetchMosques(lat1, lng1);
      };

      window.setMapMode(currentIsSat);
      setTimeout(function() { map.invalidateSize(); }, 200);
      setTimeout(function() { map.invalidateSize(); }, 700);
      window.addEventListener('resize', function() { map.invalidateSize(); });
      fetchMosques(lat1, lng1);
    } catch (err) {
      statusEl.textContent = 'Harita hatası: ' + err.message;
    }
  })();
</script>
</body>
</html>
    """.trimIndent()
}
