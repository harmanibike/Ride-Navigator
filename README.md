# Ride Navigator

A lightweight Android cycling navigation and activity tracker built with Kotlin and Jetpack Compose.

## Product features
- Bicycle profiles: MTB, Road Bike, Gravel, City Bike, Touring, Folding Bike
- Automatic online/offline map mode
- Cycling navigation with voice guidance
- Live GPS speedometer (km/h)
- Automatic ride recording with pause/resume and auto-pause
- Distance, moving time, elapsed time, average/max speed, and elevation gain
- Local ride history and route replay
- Return-to-start routing
- GPX import/export
- Offline regional map and routing packages
- Bicycle workshop and bicycle shop discovery

## Fitness data integration
- Health Connect is the primary Android integration for new installations.
- Sync cycling exercise sessions, distance, speed, elevation, and GPS route when the relevant permissions and data types are supported.
- Ask the user for explicit Health Connect permissions; never upload health or route data without consent.
- Keep the local ride record as the source of truth so tracking works without an internet connection.

Google Fit Android and REST APIs are scheduled for deprecation in 2026. New Android integrations should use Health Connect rather than build on the legacy Fit APIs.

## Technical direction
- Kotlin, Android SDK, Jetpack Compose, JDK 17
- MVVM and repository-based architecture
- Room for local rides and GPS track points
- DataStore for preferences
- MapLibre for map rendering
- OpenStreetMap-compatible map and routing data with required attribution
- Android location foreground service for reliable screen-off ride recording
- WorkManager for deferred sync when connectivity returns

## Build
Open this repository in Android Studio with JDK 17 and allow Gradle sync. GitHub Actions builds the debug APK on pushes to the main branch.

## Implementation status
This repository is an incremental development project. A dependency for Health Connect has been added; runtime permissions, ride recording, metric writing, routing, voice guidance, and downloadable offline map packages still require implementation and testing.

## Important
The app must not claim an offline map or route is available until the required regional map and routing data have actually been downloaded. Respect OpenStreetMap attribution and the terms of every tile/data provider.
