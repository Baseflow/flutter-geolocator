package com.baseflow.geolocator;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.util.Log;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mockito.MockitoAnnotations;

import io.flutter.embedding.engine.plugins.FlutterPlugin.FlutterPluginBinding;
import io.flutter.embedding.engine.plugins.activity.ActivityPluginBinding;
import io.flutter.plugin.common.BinaryMessenger;

public class GeolocatorPluginTest {
  @Mock GeolocatorLocationService mockForegroundLocationService;
  @Mock FlutterPluginBinding mockFlutterPluginBinding;
  @Mock ActivityPluginBinding mockActivityPluginBinding;
  @Mock BinaryMessenger mockMessenger;
  @Mock Context mockContext;
  @Mock Activity mockActivity;
  AutoCloseable mockCloseable;
  // android.util.Log is a stub in local unit tests and throws unless it is mocked.
  MockedStatic<Log> mockLog;
  // android.content.Intent is a stub in local unit tests and throws unless it is mocked.
  MockedConstruction<Intent> mockIntent;

  @Before
  public void setUp() {
    mockCloseable = MockitoAnnotations.openMocks(this);
    mockLog = mockStatic(Log.class);
    mockIntent = mockConstruction(Intent.class);

    when(mockFlutterPluginBinding.getApplicationContext()).thenReturn(mockContext);
    when(mockFlutterPluginBinding.getBinaryMessenger()).thenReturn(mockMessenger);
    when(mockActivityPluginBinding.getActivity()).thenReturn(mockActivity);
  }

  @After
  public void tearDown() throws Exception {
    mockIntent.close();
    mockLog.close();
    mockCloseable.close();
  }

  @Test
  public void onServiceConnected_afterAttachedToActivity_setsActivityOnForegroundService() {
    // Arrange
    GeolocatorPlugin plugin = new GeolocatorPlugin();
    plugin.onAttachedToEngine(mockFlutterPluginBinding);
    ServiceConnection serviceConnection = captureServiceConnection();
    plugin.onAttachedToActivity(mockActivityPluginBinding);

    // Act
    serviceConnection.onServiceConnected(null, createBinder());

    // Assert
    verify(mockForegroundLocationService).setActivity(mockActivity);
  }

  @Test
  public void onAttachedToActivity_afterServiceConnected_setsActivityOnForegroundService() {
    // Arrange
    GeolocatorPlugin plugin = new GeolocatorPlugin();
    plugin.onAttachedToEngine(mockFlutterPluginBinding);
    captureServiceConnection().onServiceConnected(null, createBinder());

    // Act
    plugin.onAttachedToActivity(mockActivityPluginBinding);

    // Assert
    verify(mockForegroundLocationService).setActivity(mockActivity);
  }

  @Test
  public void onDetachedFromActivity_afterServiceConnected_clearsActivityOnForegroundService() {
    // Arrange
    GeolocatorPlugin plugin = new GeolocatorPlugin();
    plugin.onAttachedToEngine(mockFlutterPluginBinding);
    plugin.onAttachedToActivity(mockActivityPluginBinding);
    captureServiceConnection().onServiceConnected(null, createBinder());

    // Act
    plugin.onDetachedFromActivity();

    // Assert
    verify(mockForegroundLocationService).setActivity(null);
  }

  @Test
  public void onServiceConnected_afterDetachedFromActivity_doesNotSetActivityOnForegroundService() {
    // Arrange
    GeolocatorPlugin plugin = new GeolocatorPlugin();
    plugin.onAttachedToEngine(mockFlutterPluginBinding);
    ServiceConnection serviceConnection = captureServiceConnection();
    plugin.onAttachedToActivity(mockActivityPluginBinding);
    plugin.onDetachedFromActivity();

    // Act
    serviceConnection.onServiceConnected(null, createBinder());

    // Assert
    verify(mockForegroundLocationService, never()).setActivity(any());
  }

  private ServiceConnection captureServiceConnection() {
    ArgumentCaptor<ServiceConnection> connectionCaptor =
        ArgumentCaptor.forClass(ServiceConnection.class);
    verify(mockContext).bindService(any(Intent.class), connectionCaptor.capture(), anyInt());
    return connectionCaptor.getValue();
  }

  private GeolocatorLocationService.LocalBinder createBinder() {
    GeolocatorLocationService.LocalBinder binder =
        mock(GeolocatorLocationService.LocalBinder.class);
    when(binder.getLocationService()).thenReturn(mockForegroundLocationService);
    return binder;
  }
}
