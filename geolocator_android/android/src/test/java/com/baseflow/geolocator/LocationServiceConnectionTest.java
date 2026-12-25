package com.baseflow.geolocator;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.util.Log;

import com.baseflow.geolocator.errors.PermissionUndefinedException;
import com.baseflow.geolocator.location.BackgroundNotification;
import com.baseflow.geolocator.location.ForegroundNotificationOptions;
import com.baseflow.geolocator.location.GeolocationManager;
import com.baseflow.geolocator.location.LocationClient;
import com.baseflow.geolocator.location.LocationOptions;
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
import io.flutter.embedding.engine.plugins.activity.ActivityPluginBinding;
import io.flutter.plugin.common.BinaryMessenger;
import io.flutter.plugin.common.BinaryMessenger.BinaryMessageHandler;
import io.flutter.plugin.common.BinaryMessenger.BinaryReply;
import io.flutter.plugin.common.EventChannel.EventSink;
import io.flutter.plugin.common.FlutterException;
import io.flutter.plugin.common.MethodCall;
import io.flutter.plugin.common.StandardMethodCodec;

/** Position streams that are listened to before the {@link GeolocatorLocationService} connects. */
public class LocationServiceConnectionTest {
  private static final String CHANNEL_NAME = "flutter.baseflow.com/geolocator_updates_android";

  @Mock PermissionManager mockPermissionManager;
  @Mock GeolocationManager mockGeolocationManager;
  @Mock GeolocatorLocationService mockLocationService;
  @Mock LocationClient mockLocationClient;
  @Mock FlutterPluginBinding mockFlutterPluginBinding;
  @Mock ActivityPluginBinding mockActivityPluginBinding;
  @Mock BinaryMessenger mockMessenger;
  @Mock Context mockContext;
  @Mock Activity mockActivity;
  AutoCloseable mockCloseable;
  // The Android classes below are stubs in local unit tests and throw unless they are mocked.
  MockedStatic<Log> mockLog;
  MockedConstruction<Intent> mockIntent;
  MockedConstruction<BackgroundNotification> mockBackgroundNotification;
  MockedStatic<PermissionManager> mockPermissionManagerClass;
  MockedStatic<GeolocationManager> mockGeolocationManagerClass;

  @Before
  public void setUp() throws PermissionUndefinedException {
    mockCloseable = MockitoAnnotations.openMocks(this);
    mockLog = mockStatic(Log.class);
    mockIntent = mockConstruction(Intent.class);
    mockBackgroundNotification = mockConstruction(BackgroundNotification.class);
    mockPermissionManagerClass = mockStatic(PermissionManager.class);
    mockGeolocationManagerClass = mockStatic(GeolocationManager.class);

    mockPermissionManagerClass
        .when(PermissionManager::getInstance)
        .thenReturn(mockPermissionManager);
    mockGeolocationManagerClass
        .when(GeolocationManager::getInstance)
        .thenReturn(mockGeolocationManager);
    when(mockPermissionManager.hasPermission(any())).thenReturn(true);
    when(mockGeolocationManager.createLocationClient(any(), anyBoolean(), any()))
        .thenReturn(mockLocationClient);
    when(mockFlutterPluginBinding.getApplicationContext()).thenReturn(mockContext);
    when(mockFlutterPluginBinding.getBinaryMessenger()).thenReturn(mockMessenger);
    when(mockActivityPluginBinding.getActivity()).thenReturn(mockActivity);
    when(mockContext.bindService(any(Intent.class), any(ServiceConnection.class), anyInt()))
        .thenReturn(true);
  }

  @After
  public void tearDown() throws Exception {
    mockGeolocationManagerClass.close();
    mockPermissionManagerClass.close();
    mockBackgroundNotification.close();
    mockIntent.close();
    mockLog.close();
    mockCloseable.close();
  }

  @Test
  public void listen_withoutNotificationBeforeServiceConnects_startsImmediately() {
    // Arrange
    GeolocatorPlugin plugin = attachPlugin();
    plugin.onAttachedToActivity(mockActivityPluginBinding);

    // Act
    listen(new HashMap<>());

    // Assert
    verify(mockGeolocationManager)
        .startPositionUpdates(eq(mockLocationClient), eq(mockActivity), any(), any());

    // Act
    connectService();

    // Assert
    verify(mockGeolocationManager).startPositionUpdates(any(), any(), any(), any());
  }

  @Test
  public void listen_withNotificationBeforeServiceConnects_startsOnceServiceConnects() {
    // Arrange
    attachPlugin();
    listen(foregroundArguments("title"));
    verify(mockGeolocationManager, never()).startPositionUpdates(any(), any(), any(), any());

    // Act
    connectService();

    // Assert
    EventSink sink = verifyServiceStartedOnce("title");
    sink.success(1);
    assertEquals(1, StandardMethodCodec.INSTANCE.decodeEnvelope(captureEvent()));
  }

  @Test
  public void listen_withNotificationAfterServiceConnects_startsImmediately() {
    // Arrange
    attachPlugin();
    connectService();

    // Act
    listen(foregroundArguments("title"));

    // Assert
    verifyServiceStartedOnce("title");
  }

  @Test
  public void cancel_beforeServiceConnects_doesNotStartWhenServiceConnects() {
    // Arrange
    attachPlugin();
    listen(foregroundArguments("title"));

    // Act
    sendToPositionChannel(new MethodCall("cancel", null));
    connectService();

    // Assert
    verifyServiceNeverStarted();
  }

  @Test
  public void listenAgain_beforeServiceConnects_startsOnlyTheLastStream() {
    // Arrange
    attachPlugin();
    listen(foregroundArguments("first"));
    sendToPositionChannel(new MethodCall("cancel", null));
    listen(foregroundArguments("second"));

    // Act
    connectService();

    // Assert
    verifyServiceStartedOnce("second");
  }

  @Test
  public void listenAgain_withoutNotificationBeforeServiceConnects_doesNotStartTheService() {
    // Arrange
    attachPlugin();
    listen(foregroundArguments("title"));
    sendToPositionChannel(new MethodCall("cancel", null));
    listen(new HashMap<>());

    // Act
    connectService();

    // Assert
    verifyServiceNeverStarted();
    verify(mockGeolocationManager).startPositionUpdates(any(), any(), any(), any());
  }

  @Test
  public void onDetachedFromEngine_beforeServiceConnects_doesNotStartWhenServiceConnects() {
    // Arrange
    GeolocatorPlugin plugin = attachPlugin();
    listen(foregroundArguments("title"));

    // Act
    plugin.onDetachedFromEngine(mockFlutterPluginBinding);
    connectService();

    // Assert
    verifyServiceNeverStarted();
  }

  @Test
  public void onDetachedFromActivity_beforeServiceConnects_stillStartsWhenServiceConnects() {
    // Arrange
    GeolocatorPlugin plugin = attachPlugin();
    plugin.onAttachedToActivity(mockActivityPluginBinding);
    listen(foregroundArguments("title"));

    // Act
    plugin.onDetachedFromActivity();
    connectService();

    // Assert
    verifyServiceStartedOnce("title");
  }

  @Test
  public void listen_withNotificationWhenServiceCannotBeBound_reportsError() {
    // Arrange
    when(mockContext.bindService(any(Intent.class), any(ServiceConnection.class), anyInt()))
        .thenReturn(false);
    attachPlugin();

    // Act
    listen(foregroundArguments("title"));

    // Assert
    assertEventIsError("ERROR_WHILE_ACQUIRING_POSITION");
  }

  @Test
  public void listen_withoutNotificationWhenServiceCannotBeBound_startsImmediately() {
    // Arrange
    when(mockContext.bindService(any(Intent.class), any(ServiceConnection.class), anyInt()))
        .thenReturn(false);
    attachPlugin();

    // Act
    listen(new HashMap<>());

    // Assert
    verify(mockGeolocationManager)
        .startPositionUpdates(eq(mockLocationClient), any(), any(), any());
    verify(mockMessenger, never()).send(eq(CHANNEL_NAME), any());
  }

  @Test
  public void onServiceConnected_whenForegroundModeIsRefused_stopsAndReportsError() {
    // Arrange
    GeolocatorLocationService service = createServiceRefusingForegroundModeOnce();
    attachPlugin();
    listen(foregroundArguments("title"));

    // Act
    connectService(service);

    // Assert
    verify(mockGeolocationManager).stopPositionUpdates(mockLocationClient);
    assertEventIsError("ERROR_WHILE_ACQUIRING_POSITION");
  }

  @Test
  public void listenAgain_afterForegroundModeWasRefused_entersForegroundMode() {
    // Arrange
    GeolocatorLocationService service = createServiceRefusingForegroundModeOnce();
    attachPlugin();
    listen(foregroundArguments("title"));
    connectService(service);
    sendToPositionChannel(new MethodCall("cancel", null));
    clearInvocations(service);

    // Act
    listen(foregroundArguments("title"));

    // Assert
    verify(service).startForeground(anyInt(), any());
  }

  private GeolocatorPlugin attachPlugin() {
    GeolocatorPlugin plugin = new GeolocatorPlugin();
    plugin.onAttachedToEngine(mockFlutterPluginBinding);
    return plugin;
  }

  private GeolocatorLocationService createServiceRefusingForegroundModeOnce() {
    GeolocatorLocationService service = spy(new GeolocatorLocationService());
    doReturn(mockContext).when(service).getApplicationContext();
    doThrow(new SecurityException("refused"))
        .doNothing()
        .when(service)
        .startForeground(anyInt(), any());
    return service;
  }

  private void connectService() {
    connectService(mockLocationService);
  }

  private void connectService(GeolocatorLocationService service) {
    ArgumentCaptor<ServiceConnection> connection = ArgumentCaptor.forClass(ServiceConnection.class);
    verify(mockContext).bindService(any(Intent.class), connection.capture(), anyInt());
    GeolocatorLocationService.LocalBinder binder =
        mock(GeolocatorLocationService.LocalBinder.class);
    when(binder.getLocationService()).thenReturn(service);
    connection.getValue().onServiceConnected(null, binder);
  }

  private void listen(Map<String, Object> arguments) {
    sendToPositionChannel(new MethodCall("listen", arguments));
  }

  private void sendToPositionChannel(MethodCall call) {
    ArgumentCaptor<BinaryMessageHandler> handler =
        ArgumentCaptor.forClass(BinaryMessageHandler.class);
    verify(mockMessenger).setMessageHandler(eq(CHANNEL_NAME), handler.capture());
    ByteBuffer message = StandardMethodCodec.INSTANCE.encodeMethodCall(call);
    message.flip();
    handler.getValue().onMessage(message, mock(BinaryReply.class));
  }

  private EventSink verifyServiceStartedOnce(String notificationTitle) {
    ArgumentCaptor<EventSink> sink = ArgumentCaptor.forClass(EventSink.class);
    verify(mockLocationService)
        .startLocationService(eq(false), any(LocationOptions.class), sink.capture());
    ArgumentCaptor<ForegroundNotificationOptions> options =
        ArgumentCaptor.forClass(ForegroundNotificationOptions.class);
    verify(mockLocationService).enableBackgroundMode(options.capture());
    assertEquals(notificationTitle, options.getValue().getNotificationTitle());
    return sink.getValue();
  }

  private void verifyServiceNeverStarted() {
    verify(mockLocationService, never()).startLocationService(anyBoolean(), any(), any());
    verify(mockLocationService, never()).enableBackgroundMode(any());
  }

  private void assertEventIsError(String code) {
    ByteBuffer event = captureEvent();
    FlutterException exception =
        assertThrows(
            FlutterException.class, () -> StandardMethodCodec.INSTANCE.decodeEnvelope(event));
    assertEquals(code, exception.code);
  }

  private ByteBuffer captureEvent() {
    ArgumentCaptor<ByteBuffer> event = ArgumentCaptor.forClass(ByteBuffer.class);
    verify(mockMessenger).send(eq(CHANNEL_NAME), event.capture());
    event.getValue().flip();
    return event.getValue();
  }

  private static Map<String, Object> foregroundArguments(String title) {
    Map<String, Object> icon = new HashMap<>();
    icon.put("name", "ic_launcher");
    icon.put("defType", "mipmap");
    Map<String, Object> config = new HashMap<>();
    config.put("notificationTitle", title);
    config.put("notificationText", "text");
    config.put("notificationChannelName", "channel");
    config.put("notificationIcon", icon);
    config.put("enableWifiLock", false);
    config.put("enableWakeLock", false);
    config.put("setOngoing", false);
    Map<String, Object> arguments = new HashMap<>();
    arguments.put("foregroundNotificationConfig", config);
    return arguments;
  }
}
