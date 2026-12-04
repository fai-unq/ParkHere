package com.example.parkhere

import android.Manifest
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Button
import android.widget.Toast

import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap

import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource

import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.IconFactory
import org.maplibre.android.annotations.Marker
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView

class MainActivity : ComponentActivity() {

    private lateinit var mapView: MapView
    private lateinit var btnParked: Button

    private var mapLibreMap: MapLibreMap? = null

    private val fusedLocationClient by lazy {
        LocationServices.getFusedLocationProviderClient(this)
    }

    private var currentLocation: LatLng? = null
    private var carMarker: Marker? = null
    private var currentMarker: Marker? = null

    private var saveWhenLocationReceived = false

    companion object {
        private const val STYLE_URL =
            "https://tiles.openfreemap.org/styles/liberty"

        private const val DEFAULT_LATITUDE = 10.3157
        private const val DEFAULT_LONGITUDE = 123.8854
    }

    // Request location permissions
    private val locationPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { permissions ->

            val granted =
                permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                        permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true

            if (granted) {
                getCurrentLocation()
            } else {

                saveWhenLocationReceived = false

                Toast.makeText(
                    this,
                    "Location permission is required to use ParkHere.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize MapLibre before loading the XML MapView
        MapLibre.getInstance(this)

        setContentView(R.layout.activity_maps)

        mapView = findViewById(R.id.mapView)
        btnParked = findViewById(R.id.btnParked)

        // Initialize MapLibre MapView
        mapView.onCreate(savedInstanceState)

        // Load OpenFreeMap style
        mapView.getMapAsync { map ->

            mapLibreMap = map

            map.setStyle(STYLE_URL) {

                // Restore previously saved parking location
                val savedLocation = restoreLocation()

                if (savedLocation != null) {
                    showCarMarker(savedLocation)
                }

                // Display current location if already received
                currentLocation?.let { location ->
                    showCurrentLocation(location)
                }

                // Choose the initial map position
                when {
                    currentLocation != null -> {
                        map.animateCamera(
                            CameraUpdateFactory.newLatLngZoom(
                                currentLocation!!,
                                17.0
                            )
                        )
                    }

                    savedLocation != null -> {
                        map.animateCamera(
                            CameraUpdateFactory.newLatLngZoom(
                                savedLocation,
                                16.0
                            )
                        )
                    }

                    else -> {
                        map.cameraPosition =
                            org.maplibre.android.camera.CameraPosition.Builder()
                                .target(
                                    LatLng(
                                        DEFAULT_LATITUDE,
                                        DEFAULT_LONGITUDE
                                    )
                                )
                                .zoom(14.0)
                                .build()
                    }
                }
            }
        }

        // I'm parked here button
        btnParked.setOnClickListener {
            saveWhenLocationReceived = true
            requestLocationPermission()
        }

        // Request permission and get current location
        requestLocationPermission()
    }

    // Check and request location permission
    private fun requestLocationPermission() {

        val fineGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val coarseGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineGranted || coarseGranted) {
            getCurrentLocation()
            return
        }

        val shouldExplain =
            shouldShowRequestPermissionRationale(
                Manifest.permission.ACCESS_FINE_LOCATION
            ) ||
                    shouldShowRequestPermissionRationale(
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )

        if (shouldExplain) {

            AlertDialog.Builder(this)
                .setTitle("Location Permission")
                .setMessage(
                    "ParkHere needs access to your location " +
                            "to show where you are and save where you parked."
                )
                .setPositiveButton("Continue") { _, _ ->

                    locationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
                .setNegativeButton("Not now") { _, _ ->
                    saveWhenLocationReceived = false
                }
                .show()

        } else {

            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    // Get the user's current location
    private fun getCurrentLocation() {

        val fineGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val coarseGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!fineGranted && !coarseGranted) {
            saveWhenLocationReceived = false
            return
        }

        try {

            fusedLocationClient.getCurrentLocation(
                Priority.PRIORITY_HIGH_ACCURACY,
                CancellationTokenSource().token
            ).addOnSuccessListener { location ->

                if (location != null) {

                    val point = LatLng(
                        location.latitude,
                        location.longitude
                    )

                    currentLocation = point

                    // Display current location
                    showCurrentLocation(point)

                    // Center map on current location
                    mapLibreMap?.animateCamera(
                        CameraUpdateFactory.newLatLngZoom(
                            point,
                            17.0
                        )
                    )

                    // Save parking location when button is clicked
                    if (saveWhenLocationReceived) {

                        saveLocation(point)
                        showCarMarker(point)

                        saveWhenLocationReceived = false

                        Toast.makeText(
                            this,
                            "Your parking location has been saved!",
                            Toast.LENGTH_SHORT
                        ).show()
                    }

                } else {

                    saveWhenLocationReceived = false

                    Toast.makeText(
                        this,
                        "Unable to get location. Please enable GPS.",
                        Toast.LENGTH_LONG
                    ).show()
                }

            }.addOnFailureListener {

                saveWhenLocationReceived = false

                Toast.makeText(
                    this,
                    "Failed to get your current location.",
                    Toast.LENGTH_SHORT
                ).show()
            }

        } catch (e: SecurityException) {

            saveWhenLocationReceived = false

            Toast.makeText(
                this,
                "Location permission is required.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // Display user's current location
    private fun showCurrentLocation(point: LatLng) {

        val map = mapLibreMap ?: return

        if (currentMarker == null) {

            currentMarker = map.addMarker(
                MarkerOptions()
                    .position(point)
                    .title("Your Current Location")
            )

        } else {

            currentMarker?.position = point
        }
    }

    // Display or move the parked car marker using car.png
    private fun showCarMarker(point: LatLng) {

        val map = mapLibreMap ?: return

        if (carMarker == null) {

            val drawable = ContextCompat.getDrawable(
                this,
                R.drawable.car
            )

            val markerOptions = MarkerOptions()
                .position(point)
                .title("Your Parked Car")

            if (drawable != null) {
                val targetWidthPx = (32 * resources.displayMetrics.density).toInt()
                val aspectRatio = if (drawable.intrinsicWidth > 0) {
                    drawable.intrinsicHeight.toFloat() / drawable.intrinsicWidth.toFloat()
                } else 1.0f
                val targetHeightPx = (targetWidthPx * aspectRatio).toInt().coerceAtLeast(1)
                val bitmap = drawable.toBitmap(width = targetWidthPx, height = targetHeightPx)
                val icon = IconFactory.getInstance(this).fromBitmap(bitmap)
                markerOptions.icon(icon)
            }

            carMarker = map.addMarker(markerOptions)

        } else {

            carMarker?.position = point
        }
    }

    // Save parking location using SharedPreferences
    private fun saveLocation(point: LatLng) {

        getPreferences(MODE_PRIVATE).edit().apply {

            putString(
                "latitude",
                point.latitude.toString()
            )

            putString(
                "longitude",
                point.longitude.toString()
            )

            apply()
        }
    }

    // Restore previously saved parking location
    private fun restoreLocation(): LatLng? {

        val sharedPreferences = getPreferences(MODE_PRIVATE)

        val latitude = sharedPreferences.getString(
            "latitude",
            null
        )?.toDoubleOrNull() ?: return null

        val longitude = sharedPreferences.getString(
            "longitude",
            null
        )?.toDoubleOrNull() ?: return null

        return LatLng(latitude, longitude)
    }

    // MapLibre lifecycle methods
    override fun onStart() {
        super.onStart()

        if (::mapView.isInitialized) {
            mapView.onStart()
        }
    }

    override fun onResume() {
        super.onResume()

        if (::mapView.isInitialized) {
            mapView.onResume()
        }
    }

    override fun onPause() {

        if (::mapView.isInitialized) {
            mapView.onPause()
        }

        super.onPause()
    }

    override fun onStop() {

        if (::mapView.isInitialized) {
            mapView.onStop()
        }

        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {

        super.onSaveInstanceState(outState)

        if (::mapView.isInitialized) {
            mapView.onSaveInstanceState(outState)
        }
    }

    override fun onLowMemory() {

        super.onLowMemory()

        if (::mapView.isInitialized) {
            mapView.onLowMemory()
        }
    }

    override fun onDestroy() {

        if (::mapView.isInitialized) {
            mapView.onDestroy()
        }

        super.onDestroy()
    }
}
