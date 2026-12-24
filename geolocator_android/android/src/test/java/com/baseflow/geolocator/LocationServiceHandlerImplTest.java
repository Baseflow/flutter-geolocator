package com.baseflow.geolocator;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.notNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.util.Log;

import androidx.core.content.ContextCompat;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mockito.MockitoAnnotations;

import java.nio.ByteBuffer;

import io.flutter.embedding.engine.plugins.FlutterPlugin.FlutterPluginBinding;
import io.flutter.plugin.common.BinaryMessenger;
import io.flutter.plugin.common.BinaryMessenger.BinaryMessageHandler;
import io.flutter.plugin.common.BinaryMessenger.BinaryReply;
import io.flutter.plugin.common.MethodCall;
import io.flutter.plugin.common.StandardMethodCodec;

public class LocationServiceHandlerImplTest {
  private static final String CHANNEL_NAME =
      "flutter.baseflow.com/geolocator_service_updates_android";

  @Mock FlutterPluginBinding mockFlutterPluginBinding;
  @Mock BinaryMessenger mockMessenger;
  @Mock Context mockContext;
  AutoCloseable mockCloseable;
  // The Android classes below are stubs in local unit tests and throw unless they are mocked.
  MockedStatic<Log> mockLog;
  MockedStatic<ContextCompat> mockContextCompat;
  MockedConstruction<Intent> mockIntent;
  MockedConstruction<IntentFilter> mockIntentFilter;

  @Before
  public void setUp() {
    mockCloseable = MockitoAnnotations.openMocks(this);
    mockLog = mockStatic(Log.class);
    mockContextCompat = mockStatic(ContextCompat.class);
    mockIntent = mockConstruction(Intent.class);
    mockIntentFilter = mockConstruction(IntentFilter.class);

    when(mockFlutterPluginBinding.getApplicationContext()).thenReturn(mockContext);
    when(mockFlutterPluginBinding.getBinaryMessenger()).thenReturn(mockMessenger);
  }

  @After
  public void tearDown() throws Exception {
    mockIntentFilter.close();
    mockIntent.close();
    mockContextCompat.close();
    mockLog.close();
    mockCloseable.close();
  }

  @Test
  public void onDetachedFromEngine_whileListeningToServiceStatus_unregistersReceiver() {
    // Arrange
    GeolocatorPlugin plugin = new GeolocatorPlugin();
    plugin.onAttachedToEngine(mockFlutterPluginBinding);
    sendToServiceStatusChannel("listen");
    BroadcastReceiver receiver = captureRegisteredReceiver();
    verify(mockContext, never()).unregisterReceiver(any());

    // Act
    plugin.onDetachedFromEngine(mockFlutterPluginBinding);

    // Assert
    verify(mockContext).unregisterReceiver(receiver);
  }

  @Test
  public void onDetachedFromEngine_afterServiceStatusCancelled_doesNotUnregisterReceiverAgain() {
    // Arrange
    GeolocatorPlugin plugin = new GeolocatorPlugin();
    plugin.onAttachedToEngine(mockFlutterPluginBinding);
    sendToServiceStatusChannel("listen");
    BroadcastReceiver receiver = captureRegisteredReceiver();
    sendToServiceStatusChannel("cancel");
    verify(mockContext).unregisterReceiver(receiver);

    // Act
    plugin.onDetachedFromEngine(mockFlutterPluginBinding);

    // Assert
    verify(mockContext).unregisterReceiver(any());
  }

  private void sendToServiceStatusChannel(String method) {
    ArgumentCaptor<BinaryMessageHandler> handlerCaptor =
        ArgumentCaptor.forClass(BinaryMessageHandler.class);
    verify(mockMessenger).setMessageHandler(eq(CHANNEL_NAME), handlerCaptor.capture());
    ByteBuffer message = StandardMethodCodec.INSTANCE.encodeMethodCall(new MethodCall(method, null));
    message.flip();
    handlerCaptor.getValue().onMessage(message, mock(BinaryReply.class));
  }

  private BroadcastReceiver captureRegisteredReceiver() {
    ArgumentCaptor<BroadcastReceiver> receiverCaptor =
        ArgumentCaptor.forClass(BroadcastReceiver.class);
    mockContextCompat.verify(
        () ->
            ContextCompat.registerReceiver(
                eq(mockContext), receiverCaptor.capture(), notNull(), anyInt()));
    return receiverCaptor.getValue();
  }
}
