# Plateful Food Delivery Driver

Independent Flutter driver application. The existing RAI/RailCab application is unchanged and was used only as an architectural reference.

## RAI migration map

| RAI concept | Food-delivery concept |
|---|---|
| Ride request | Delivery assignment |
| Pickup point | Restaurant |
| Passenger drop | Customer address |
| Accept ride | Accept delivery |
| Reached pickup | Reached restaurant |
| Start ride | Confirm food pickup / start delivery |
| Reached destination | Reached customer |
| Complete ride | Complete order delivery |
| Ride earnings | Delivery earnings |

Reused patterns: Riverpod state, GoRouter navigation, Dio interceptors, secure token storage, geolocator permissions/current position, feature-first folders, large action controls, and external map navigation. Taxi-specific pricing and passenger-trip logic were not copied.

## Configuration

The defaults target `http://35.154.15.238:9003`. Override per build:

```powershell
flutter run --dart-define=API_BASE_URL=http://35.154.15.238:9003 --dart-define=SOCKET_URL=ws://35.154.15.238:9003/ws
```

Development driver credentials seeded by the backend:

- Mobile: `919700000001`
- Password: `Driver@123`

## Commands

```powershell
cd C:\customer-apps\customer-app\food-delivery-platform\driver-app
flutter pub get
flutter analyze
flutter test
flutter run -d chrome --web-port 5001 --dart-define=API_BASE_URL=http://35.154.15.238:9003
flutter build apk --release --dart-define=API_BASE_URL=http://35.154.15.238:9003 --dart-define=SOCKET_URL=ws://35.154.15.238:9003/ws
```

APK output: `build\app\outputs\flutter-apk\app-release.apk`.

Android uses clear-text HTTP for the current development server. Replace this with HTTPS before production release.
