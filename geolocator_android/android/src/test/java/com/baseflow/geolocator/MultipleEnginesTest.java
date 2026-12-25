package com.baseflow.geolocator;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.util.Log;

import com.baseflow.geolocator.errors.PermissionUndefinedException;
import com.baseflow.geolocator.location.GeolocationManager;
import com.baseflow.geolocator.location.LocationClient;
import com.baseflow.geolocator.permission.PermissionManager;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mockito.MockitoAnnotations;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

import io.flutter.embedding.engine.plugins.FlutterPlugin.FlutterPluginBinding;
import io.flutter.plugin.common.BinaryMessenger;
import io.flutter.plugin.common.BinaryMessenger.BinaryMessageHandler;
import io.flutter.plugin.common.BinaryMessenger.BinaryReply;
import io.flutter.plugin.common.MethodCall;
import io.flutter.plugin.common.StandardMethodCodec;

/** Flutter engines that share one {@link GeolocatorLocationService}. */
public class MultipleEnginesTest {
  private static final String CHANNEL_NAME = "flutter.baseflow.com/geolocator_updates_android";

  @Mock PermissionManager mockPermissionManager;
  @Mock GeolocationManager mockGeolocationManager;
  @Mock Context mockServiceContext;
  AutoCloseable mockCloseable;
  // The Android classes below are stubs in local unit tests and throw unless they are mocked.
  MockedStatic<Log> mockLog;
  MockedConstruction<Intent> mockIntent;
  MockedStatic<PermissionManager> mockPermissionManagerClass;
  MockedStatic<GeolocationManager> mockGeolocationManagerClass;
  GeolocatorLocationService service;

  @Before
  public void setUp() throws PermissionUndefinedException {
    mockCloseable = MockitoAnnotations.openMocks(this);
    mockLog = mockStatic(Log.class);
    mockIntent = mockConstruction(Intent.class);
    mockPermissionManagerClass = mockStatic(PermissionManager.class);
    mockGeolocationManagerClass = mockStatic(GeolocationManager.class);

    mockPermissionManagerClass
        .when(PermissionManager::getInstance)
        .thenReturn(mockPermissionManager);
    mockGeolocationManagerClass
        .when(GeolocationManager::getInstance)
        .thenReturn(mockGeolocationManager);
    when(mockPermissionManager.hasPermission(any())).thenReturn(true);

    service = spy(new GeolocatorLocationService());
    doReturn(mockServiceContext).when(service).getApplicationContext();
    doNothing().when(service).enableBackgroundMode(any());
    doNothing().when(service).disableBackgroundMode();
  }

  @After
  public void tearDown() throws Exception {
    mockGeolocationManagerClass.close();
    mockPermissionManagerClass.close();
    mockIntent.close();
    mockLog.close();
    mockCloseable.close();
  }

  @Test
  public void detach_whileAnotherEngineIsIdle_stopsTheStreamAndTheForegroundService() {
    // Arrange
    Engine ui = new Engine();
    new Engine();
    LocationClient client = ui.listenWithNotification();

    // Act
    ui.detach();

    // Assert
    verify(mockGeolocationManager).stopPositionUpdates(client);
    verify(service).disableBackgroundMode();
  }

  @Test
  public void cancel_afterReopeningWhileAnotherEngineIsIdle_stopsTheForegroundService() {
    // Arrange
    Engine closed = new Engine();
    new Engine();
    closed.listenWithNotification();
    closed.detach();
    Engine reopened = new Engine();
    LocationClient client = reopened.listenWithNotification();
    clearInvocations(service);

    // Act
    reopened.cancel();

    // Assert
    verify(mockGeolocationManager).stopPositionUpdates(client);
    verify(service).disableBackgroundMode();
  }

  @Test
  public void detach_whileAnotherEngineUsesTheForegroundService_stopsOnlyItsOwnStream() {
    // Arrange
    Engine ui = new Engine();
    Engine background = new Engine();
    LocationClient backgroundClient = background.listenWithNotification();
    LocationClient uiClient = ui.listenWithNotification();

    // Act
    ui.detach();

    // Assert
    verify(mockGeolocationManager).stopPositionUpdates(uiClient);
    verify(mockGeolocationManager, never()).stopPositionUpdates(backgroundClient);
    verify(service, never()).disableBackgroundMode();

    // Act
    background.cancel();

    // Assert
    verify(mockGeolocationManager).stopPositionUpdates(backgroundClient);
    verify(service).disableBackgroundMode();
  }

  @Test
  public void cancel_byBothEngines_stopsTheForegroundServiceAfterTheLastOne() {
    // Arrange
    Engine first = new Engine();
    Engine second = new Engine();
    LocationClient firstClient = first.listenWithNotification();
    LocationClient secondClient = second.listenWithNotification();

    // Act
    first.cancel();

    // Assert
    verify(mockGeolocationManager).stopPositionUpdates(firstClient);
    verify(mockGeolocationManager, never()).stopPositionUpdates(secondClient);
    verify(service, never()).disableBackgroundMode();

    // Act
    second.cancel();

    // Assert
    verify(mockGeolocationManager).stopPositionUpdates(secondClient);
    verify(service).disableBackgroundMode();
  }

  @Test
  public void cancel_ofAStreamWithoutNotification_keepsTheForegroundServiceOfAnotherEngine() {
    // Arrange
    Engine background = new Engine();
    Engine ui = new Engine();
    LocationClient backgroundClient = background.listenWithNotification();
    LocationClient uiClient = ui.listen(new HashMap<>());

    // Act
    ui.cancel();

    // Assert
    verify(mockGeolocationManager).stopPositionUpdates(uiClient);
    verify(mockGeolocationManager, never()).stopPositionUpdates(backgroundClient);
    verify(service, never()).disableBackgroundMode();
  }

  @Test
  public void detach_ofAnIdleEngine_keepsTheForegroundServiceOfAnotherEngine() {
    // Arrange
    Engine background = new Engine();
    Engine ui = new Engine();
    LocationClient client = background.listenWithNotification();

    // Act
    ui.detach();

    // Assert
    verify(mockGeolocationManager, never()).stopPositionUpdates(client);
    verify(service, never()).disableBackgroundMode();
  }

  @Test
  public void cancel_byTheOnlyEngine_stopsTheStreamAndTheForegroundService() {
    // Arrange
    Engine engine = new Engine();
    LocationClient client = engine.listenWithNotification();

    // Act
    engine.cancel();

    // Assert
    verify(mockGeolocationManager).stopPositionUpdates(client);
    verify(service).disableBackgroundMode();
  }

  @Test
  public void detach_ofTheOnlyEngine_stopsTheStreamAndTheForegroundService() {
    // Arrange
    Engine engine = new Engine();
    LocationClient client = engine.listenWithNotification();

    // Act
    engine.detach();

    // Assert
    verify(mockGeolocationManager).stopPositionUpdates(client);
    verify(service).disableBackgroundMode();
  }

  @Test
  public void cancel_afterAListenThatFailedInTheForegroundService_stopsTheForegroundService() {
    // Arrange
    Engine engine = new Engine();
    new Engine();
    doThrow(new SecurityException("refused"))
        .doNothing()
        .when(service)
        .enableBackgroundMode(any());
    LocationClient failedClient = engine.listenWithNotification();
    LocationClient client = engine.listenWithNotification();
    clearInvocations(service);

    // Act
    engine.cancel();

    // Assert
    verify(mockGeolocationManager).stopPositionUpdates(failedClient);
    verify(mockGeolocationManager).stopPositionUpdates(client);
    verify(service).disableBackgroundMode();
  }

  @Test
  public void detachFromActivity_afterAListenThatFailed_keepsTheForegroundService() {
    // Arrange
    Engine engine = new Engine();
    doThrow(new SecurityException("refused"))
        .doNothing()
        .when(mockGeolocationManager)
        .startPositionUpdates(any(), any(), any(), any());
    engine.listen(new HashMap<>());
    LocationClient client = engine.listenWithNotification();

    // Act
    engine.plugin.onDetachedFromActivity();

    // Assert
    verify(mockGeolocationManager, never()).stopPositionUpdates(client);
    verify(service, never()).disableBackgroundMode();
  }

  private class Engine {
    final FlutterPluginBinding binding = mock(FlutterPluginBinding.class);
    final GeolocatorPlugin plugin = new GeolocatorPlugin();
    final BinaryMessageHandler positionChannel;

    Engine() {
      Context context = mock(Context.class);
      BinaryMessenger messenger = mock(BinaryMessenger.class);
      when(binding.getApplicationContext()).thenReturn(context);
      when(binding.getBinaryMessenger()).thenReturn(messenger);
      when(context.bindService(any(Intent.class), any(ServiceConnection.class), anyInt()))
          .thenReturn(true);

      plugin.onAttachedToEngine(binding);

      ArgumentCaptor<BinaryMessageHandler> handler =
          ArgumentCaptor.forClass(BinaryMessageHandler.class);
      verify(messenger).setMessageHandler(eq(CHANNEL_NAME), handler.capture());
      positionChannel = handler.getValue();

      ArgumentCaptor<ServiceConnection> connection =
          ArgumentCaptor.forClass(ServiceConnection.class);
      verify(context).bindService(any(Intent.class), connection.capture(), anyInt());
      GeolocatorLocationService.LocalBinder binder =
          mock(GeolocatorLocationService.LocalBinder.class);
      when(binder.getLocationService()).thenReturn(service);
      connection.getValue().onServiceConnected(null, binder);
    }

    LocationClient listenWithNotification() {
      Map<String, Object> icon = new HashMap<>();
      icon.put("name", "ic_launcher");
      icon.put("defType", "mipmap");
      Map<String, Object> config = new HashMap<>();
      config.put("notificationTitle", "title");
      config.put("notificationText", "text");
      config.put("notificationChannelName", "channel");
      config.put("notificationIcon", icon);
      config.put("enableWifiLock", false);
      config.put("enableWakeLock", false);
      config.put("setOngoing", false);
      Map<String, Object> arguments = new HashMap<>();
      arguments.put("foregroundNotificationConfig", config);
      return listen(arguments);
    }

    LocationClient listen(Map<String, Object> arguments) {
      LocationClient client = mock(LocationClient.class);
      when(mockGeolocationManager.createLocationClient(any(), anyBoolean(), any()))
          .thenReturn(client);
      send(new MethodCall("listen", arguments));
      verify(mockGeolocationManager).startPositionUpdates(eq(client), any(), any(), any());
      return client;
    }

    void cancel() {
      send(new MethodCall("cancel", null));
    }

    void detach() {
      plugin.onDetachedFromEngine(binding);
    }

    private void send(MethodCall call) {
      ByteBuffer message = StandardMethodCodec.INSTANCE.encodeMethodCall(call);
      message.flip();
      positionChannel.onMessage(message, mock(BinaryReply.class));
    }
  }
}
