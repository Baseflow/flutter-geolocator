@TestOn('browser')
library;

import 'dart:js_interop';
import 'dart:js_interop_unsafe';

import 'package:flutter_test/flutter_test.dart';
import 'package:geolocator_web/src/html_geolocation_manager.dart';
import 'package:web/web.dart' as web;

@JSExport()
class FakeGeolocation {
  web.PositionOptions? options;

  void getCurrentPosition(
    JSFunction success,
    JSFunction error,
    web.PositionOptions options,
  ) {
    this.options = options;
  }

  int watchPosition(
    JSFunction success,
    JSFunction error,
    web.PositionOptions options,
  ) {
    this.options = options;
    return 1;
  }

  void clearWatch(int watchId) {}
}

@JS('Object.defineProperty')
external void _defineProperty(
  JSObject object,
  String name,
  JSObject descriptor,
);

void main() {
  late FakeGeolocation geolocation;
  late HtmlGeolocationManager manager;

  setUp(() {
    geolocation = FakeGeolocation();
    // Shadows the getter that `navigator` inherits from its prototype.
    _defineProperty(
      web.window.navigator,
      'geolocation',
      {
            'configurable': true,
            'value': createJSInteropWrapper(geolocation),
          }.jsify()!
          as JSObject,
    );
    manager = HtmlGeolocationManager();
  });

  tearDown(() {
    web.window.navigator.delete('geolocation'.toJS);
  });

  final requests = <String, void Function({Duration? timeout})>{
    'getCurrentPosition': ({timeout}) =>
        manager.getCurrentPosition(timeout: timeout),
    'watchPosition': ({timeout}) {
      final subscription = manager
          .watchPosition(timeout: timeout)
          .listen((_) {});
      addTearDown(subscription.cancel);
    },
  };

  requests.forEach((name, request) {
    group(name, () {
      test('passes the timeout to the browser in milliseconds', () {
        request(timeout: const Duration(seconds: 5));

        expect(geolocation.options!.timeout, 5000);
      });

      test('uses a timeout of one day when none is given', () {
        request();

        expect(
          geolocation.options!.timeout,
          const Duration(days: 1).inMilliseconds,
        );
      });
    });
  });
}
