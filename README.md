# Ride Navigator

A lightweight Android cycling navigation app built with Kotlin and Jetpack Compose.

## Planned features
- Bicycle profiles: MTB, Road Bike, Gravel, City Bike, Touring, Folding Bike
- Automatic online/offline map mode
- Map and voice navigation
- All-terrain route preferences with bicycle access restrictions
- Elevation profile and ride recording
- Return-to-start routing
- GPX import/export
- Bicycle workshop and bicycle shop discovery

## Technical direction
- Kotlin, Android SDK, Jetpack Compose
- MVVM and repository-based architecture
- Room for local ride history
- DataStore for preferences
- MapLibre for map rendering (integration stage)
- OpenStreetMap data with required attribution
- Offline routing engine to be evaluated and integrated separately

## Build
Open this repository in Android Studio with JDK 17 and allow Gradle sync. The initial project is a foundation; map rendering, GPS tracking, offline map packages, routing, and voice guidance are planned implementation stages.

## Important
The app must not claim an offline map or route is available until the required regional map and routing data have actually been downloaded. Respect OpenStreetMap attribution and the terms of every tile/data provider.
