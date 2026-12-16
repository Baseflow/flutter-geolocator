## 0.3.1

- Bumps `flutter_lints` to version 6.0.0.
- Updates the example app to `baseflow_plugin_template` 3.0.0 and `cupertino_icons` 2.0.0.

## 0.3.0

- Raises the minimum SDK to Dart 3.12 and Flutter 3.44.
- Bump `flutter_lints` of package to version 5.0.0.

## 0.2.5

- Bump `flutter_lints` to version 5.0.0. Later added: of the example project.

## 0.2.4

* Updates dart SDk to `sdk: ^3.5.0`
* Fixed analyzzer issues example project

## 0.2.3

* Fixes crash under Windows when RequestAcess is called while the Geolocation Service is disabled. (#1455)

## 0.2.2

* Fixes crash under Windows when getCurrentPosition method is called. (#1240)

## 0.2.1

* Exposes altitude accuracy to the `Position` class.

## 0.2.0

* **BREAKING CHANGE:** Synchronizes the default values of `Position.altitude`, `Position.heading` and `Position.speed` with the other platforms and return 0.0 if the value is not known.
* Migrates the `target_compile_options` to use `/await:strict` to make the options compatible with C++ 20.

## 0.1.3

* Adds a `PositionStatus::Initializing` status consideration since it triggers the state change 
if "Let apps access your location" toggle option is switched ON from OFF.

## 0.1.2

* Adds improved Flutter analysis and resolved warnings.
* Updates dependencies to current versions.
* Fixes plugin registration in `dart_plugin_registrant.dart`.

## 0.1.1

* Fixes repository URL of the package.

## 0.1.0

* Adds an initial implementation of Windows support for the geolocator plugin.
