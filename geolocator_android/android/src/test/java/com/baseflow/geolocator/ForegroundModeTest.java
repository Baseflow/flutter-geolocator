package com.baseflow.geolocator;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.os.PowerManager;
import android.util.Log;

import com.baseflow.geolocator.errors.PermissionUndefinedException;
import com.baseflow.geolocator.location.BackgroundNotification;
import com.baseflow.geolocator.location.GeolocationManager;
import com.baseflow.geolocator.location.LocationClient;
import com.baseflow.geolocator.permission.PermissionManager;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mockito.MockitoAnnotations;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.flutter.plugin.common.BinaryMessenger;
import io.flutter.plugin.common.BinaryMessenger.BinaryMessageHandler;
import io.flutter.plugin.common.BinaryMessenger.BinaryReply;
import io.flutter.plugin.common.FlutterException;
import io.flutter.plugin.common.MethodCall;
import io.flutter.plugin.common.StandardMethodCodec;

/** Position streams that run the connected {@link GeolocatorLocationService} in the foreground. */
public class ForegroundModeTest {
  private static final String CHANNEL_NAME = "flutter.baseflow.com/geolocator_updates_android";

  @Mock PermissionManager mockPermissionManager;
  @Mock GeolocationManager mockGeolocationManager;
  @Mock LocationClient mockLocationClient;
  @Mock Context mockContext;
  @Mock PowerManager mockPowerManager;
  @Mock PowerManager.WakeLock mockWakeLock;
  AutoCloseable mockCloseable;
  // The Android classes below are stubs in local unit tests and throw unless they are mocked.
  MockedStatic<Log> mockLog;
  MockedConstruction<BackgroundNotification> mockBackgroundNotification;
  GeolocatorLocationService service;
  Engine engine;

  @Before
  public void setUp() throws PermissionUndefinedException {
    mockCloseable = MockitoAnnotations.openMocks(this);
    mockLog = mockStatic(Log.class);
    mockBackgroundNotification = mockConstruction(BackgroundNotification.class);

    when(mockPermissionManager.hasPermission(any())).thenReturn(true);
    when(mockGeolocationManager.createLocationClient(any(), anyBoolean(), any()))
        .thenReturn(mockLocationClient);
    when(mockContext.getSystemService(Context.POWER_SERVICE)).thenReturn(mockPowerManager);
    when(mockPowerManager.newWakeLock(anyInt(), any())).thenReturn(mockWakeLock);

    service = spy(new GeolocatorLocationService());
    doReturn(mockContext).when(service).getApplicationContext();
    doNothing().when(service).startForeground(anyInt(), any());
    doNothing().when(service).stopForeground(anyBoolean());
    service.setGeolocationManager(mockGeolocationManager);
    engine = new Engine();
  }

  @After
  public void tearDown() throws Exception {
    mockBackgroundNotification.close();
    mockLog.close();
    mockCloseable.close();
  }

  @Test
  public void listen_entersForegroundModeAndStartsPositionUpdates() {
    // Act
    engine.listen(foregroundArguments(false));

    // Assert
    verify(service).startForeground(anyInt(), any());
    verifyPositionUpdatesStartedOnce();
    assertEquals(0, engine.events().size());
  }

  @Test
  public void cancel_stopsPositionUpdatesAndLeavesForegroundMode() {
    // Arrange
    engine.listen(foregroundArguments(false));

    // Act
    engine.cancel();

    // Assert
    verify(mockGeolocationManager).stopPositionUpdates(mockLocationClient);
    verify(service).stopForeground(true);
  }

  @Test
  public void listen_withoutNotification_doesNotEnterForegroundMode() {
    // Act
    engine.listen(new HashMap<>());

    // Assert
    verifyPositionUpdatesStartedOnce();
    verify(service, never()).startForeground(anyInt(), any());
  }

  @Test
  public void listen_whenForegroundModeIsRefused_doesNotStartPositionUpdates() {
    // Arrange
    refuseForegroundMode();

    // Act
    engine.listen(foregroundArguments(false));

    // Assert
    verifyPositionUpdatesNeverStarted();
  }

  @Test
  public void listen_whenForegroundModeIsRefused_reportsError() {
    // Arrange
    refuseForegroundMode();

    // Act
    engine.listen(foregroundArguments(false));

    // Assert
    assertEquals(1, engine.events().size());
    assertIsError(engine.events().get(0));
  }

  @Test
  public void cancel_afterForegroundModeWasRefused_succeeds() {
    // Arrange
    refuseForegroundMode();
    engine.listen(foregroundArguments(false));

    // Act
    ByteBuffer reply = engine.cancel();

    // Assert
    assertNull(StandardMethodCodec.INSTANCE.decodeEnvelope(reply));
  }

  @Test
  public void listenAgain_whenForegroundModeIsRefusedAgain_reportsErrorAgain() {
    // Arrange
    refuseForegroundMode();
    engine.listen(foregroundArguments(false));
    engine.cancel();

    // Act
    engine.listen(foregroundArguments(false));

    // Assert
    verifyPositionUpdatesNeverStarted();
    assertEquals(2, engine.events().size());
    assertIsError(engine.events().get(1));
  }

  @Test
  public void listenAgain_whenForegroundModeIsNoLongerRefused_startsAndCanBeCancelled() {
    // Arrange
    refuseForegroundMode();
    engine.listen(foregroundArguments(false));
    engine.cancel();
    doNothing().when(service).startForeground(anyInt(), any());

    // Act
    engine.listen(foregroundArguments(false));

    // Assert
    verify(service, times(2)).startForeground(anyInt(), any());
    verifyPositionUpdatesStartedOnce();

    // Act
    engine.cancel();

    // Assert
    InOrder inOrder = inOrder(mockGeolocationManager, service);
    inOrder.verify(mockGeolocationManager).stopPositionUpdates(mockLocationClient);
    inOrder.verify(service).stopForeground(true);
  }

  @Test
  public void listen_whenWakeLockIsRefused_leavesForegroundModeAndReportsError() {
    // Arrange
    doThrow(new SecurityException("refused")).when(mockWakeLock).acquire();

    // Act
    engine.listen(foregroundArguments(true));

    // Assert
    verifyPositionUpdatesNeverStarted();
    verify(service).stopForeground(true);
    assertEquals(1, engine.events().size());
    assertIsError(engine.events().get(0));
  }

  @Test
  public void listen_whenWakeLockIsRefused_keepsForegroundModeOfAnotherEngine() {
    // Arrange
    new Engine().listen(foregroundArguments(false));
    doThrow(new SecurityException("refused")).when(mockWakeLock).acquire();

    // Act
    engine.listen(foregroundArguments(true));

    // Assert
    verifyPositionUpdatesStartedOnce();
    verify(service, never()).stopForeground(anyBoolean());
    assertEquals(1, engine.events().size());
    assertIsError(engine.events().get(0));
  }

  @Test
  public void cancel_afterWakeLockWasRefused_keepsPositionUpdatesOfAnotherEngine() {
    // Arrange
    Engine other = new Engine();
    other.listen(foregroundArguments(false));
    doThrow(new SecurityException("refused")).when(mockWakeLock).acquire();
    engine.listen(foregroundArguments(true));

    // Act
    engine.cancel();

    // Assert
    verify(mockGeolocationManager, never()).stopPositionUpdates(any());
    verify(service, never()).stopForeground(anyBoolean());

    // Act
    other.cancel();

    // Assert
    verify(mockGeolocationManager).stopPositionUpdates(mockLocationClient);
    verify(service).stopForeground(true);
  }

  @Test
  public void listen_whenPositionUpdatesCannotStart_leavesForegroundModeAndReportsError() {
    // Arrange
    doThrow(new IllegalArgumentException("invalid"))
        .when(mockGeolocationManager)
        .startPositionUpdates(any(), any(), any(), any());

    // Act
    engine.listen(foregroundArguments(false));

    // Assert
    verify(service).stopForeground(true);
    assertEquals(1, engine.events().size());
    assertIsError(engine.events().get(0));
  }

  private void refuseForegroundMode() {
    doThrow(new IllegalStateException("refused")).when(service).startForeground(anyInt(), any());
  }

  private void verifyPositionUpdatesStartedOnce() {
    verify(mockGeolocationManager)
        .startPositionUpdates(eq(mockLocationClient), any(), any(), any());
  }

  private void verifyPositionUpdatesNeverStarted() {
    verify(mockGeolocationManager, never()).startPositionUpdates(any(), any(), any(), any());
  }

  private static void assertIsError(ByteBuffer event) {
    FlutterException exception =
        assertThrows(
            FlutterException.class, () -> StandardMethodCodec.INSTANCE.decodeEnvelope(event));
    assertEquals("ERROR_WHILE_ACQUIRING_POSITION", exception.code);
  }

  private static Map<String, Object> foregroundArguments(boolean enableWakeLock) {
    Map<String, Object> icon = new HashMap<>();
    icon.put("name", "ic_launcher");
    icon.put("defType", "mipmap");
    Map<String, Object> config = new HashMap<>();
    config.put("notificationTitle", "title");
    config.put("notificationText", "text");
    config.put("notificationChannelName", "channel");
    config.put("notificationIcon", icon);
    config.put("enableWifiLock", false);
    config.put("enableWakeLock", enableWakeLock);
    config.put("setOngoing", false);
    Map<String, Object> arguments = new HashMap<>();
    arguments.put("foregroundNotificationConfig", config);
    return arguments;
  }

  /** The position stream of one Flutter engine, driven through its real event channel. */
  private class Engine {
    private final BinaryMessenger messenger = mock(BinaryMessenger.class);
    private final BinaryMessageHandler channel;

    Engine() {
      StreamHandlerImpl streamHandler =
          new StreamHandlerImpl(mockPermissionManager, mockGeolocationManager);
      streamHandler.startListening(mockContext, messenger);
      streamHandler.setForegroundLocationService(service);
      service.flutterEngineConnected();
      ArgumentCaptor<BinaryMessageHandler> handler =
          ArgumentCaptor.forClass(BinaryMessageHandler.class);
      verify(messenger).setMessageHandler(eq(CHANNEL_NAME), handler.capture());
      channel = handler.getValue();
    }

    void listen(Map<String, Object> arguments) {
      send(new MethodCall("listen", arguments));
    }

    ByteBuffer cancel() {
      return send(new MethodCall("cancel", null));
    }

    List<ByteBuffer> events() {
      ArgumentCaptor<ByteBuffer> events = ArgumentCaptor.forClass(ByteBuffer.class);
      verify(messenger, atLeast(0)).send(eq(CHANNEL_NAME), events.capture());
      for (ByteBuffer event : events.getAllValues()) {
        event.rewind();
      }
      return events.getAllValues();
    }

    private ByteBuffer send(MethodCall call) {
      BinaryReply reply = mock(BinaryReply.class);
      channel.onMessage(readable(StandardMethodCodec.INSTANCE.encodeMethodCall(call)), reply);
      ArgumentCaptor<ByteBuffer> envelope = ArgumentCaptor.forClass(ByteBuffer.class);
      verify(reply).reply(envelope.capture());
      return readable(envelope.getValue());
    }

    private ByteBuffer readable(ByteBuffer buffer) {
      buffer.flip();
      return buffer;
    }
  }
}
