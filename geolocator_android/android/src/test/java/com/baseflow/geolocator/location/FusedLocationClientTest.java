package com.baseflow.geolocator.location;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import android.app.Activity;
import android.content.Context;
import android.os.Looper;
import android.os.Process;

import com.baseflow.geolocator.errors.ErrorCallback;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.common.api.ResolvableApiException;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.LocationSettingsRequest;
import com.google.android.gms.location.LocationSettingsResponse;
import com.google.android.gms.location.LocationSettingsStatusCodes;
import com.google.android.gms.location.SettingsClient;
import com.google.android.gms.tasks.OnFailureListener;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.android.gms.tasks.Task;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.MockitoAnnotations;

public class FusedLocationClientTest {
  @Mock Context mockContext;
  @Mock Activity mockActivity;
  @Mock SettingsClient mockSettingsClient;
  @Mock FusedLocationProviderClient mockProviderClient;
  @Mock PositionChangedCallback mockPositionChangedCallback;
  @Mock ErrorCallback mockErrorCallback;
  AutoCloseable mockCloseable;
  MockedStatic<LocationServices> mockLocationServices;
  MockedStatic<Looper> mockLooper;
  // LocationRequest.toString(), used in Mockito's failure messages, needs Process.
  MockedStatic<Process> mockProcess;

  @Before
  public void setUp() {
    mockCloseable = MockitoAnnotations.openMocks(this);
    mockProcess = mockStatic(Process.class);
    mockLooper = mockStatic(Looper.class);
    mockLocationServices = mockStatic(LocationServices.class);
    mockLocationServices
        .when(() -> LocationServices.getSettingsClient(any(Context.class)))
        .thenReturn(mockSettingsClient);
    mockLocationServices
        .when(() -> LocationServices.getFusedLocationProviderClient(any(Context.class)))
        .thenReturn(mockProviderClient);
  }

  @After
  public void tearDown() throws Exception {
    mockLocationServices.close();
    mockLooper.close();
    mockProcess.close();
    mockCloseable.close();
  }

  @Test
  public void stopPositionUpdates_beforeSettingsCheckSucceeds_doesNotRequestUpdates() {
    // Arrange
    SettingsCheck check = new SettingsCheck();
    FusedLocationClient client = startClient(check);

    // Act
    client.stopPositionUpdates();
    check.succeed();

    // Assert
    verifyUpdatesNeverRequested();
  }

  @Test
  public void stopPositionUpdates_beforeSettingsChangeIsUnavailable_doesNotRequestUpdates() {
    // Arrange
    SettingsCheck check = new SettingsCheck();
    FusedLocationClient client = startClient(check);
    ApiException exception = mock(ApiException.class);
    when(exception.getStatusCode())
        .thenReturn(LocationSettingsStatusCodes.SETTINGS_CHANGE_UNAVAILABLE);

    // Act
    client.stopPositionUpdates();
    check.fail(exception);

    // Assert
    verifyUpdatesNeverRequested();
  }

  @Test
  public void stopPositionUpdates_beforeResolutionIsRequired_doesNotShowDialogOrReportError()
      throws Exception {
    // Arrange
    SettingsCheck check = new SettingsCheck();
    FusedLocationClient client = startClient(check);
    ResolvableApiException exception = mock(ResolvableApiException.class);
    when(exception.getStatusCode()).thenReturn(LocationSettingsStatusCodes.RESOLUTION_REQUIRED);

    // Act
    client.stopPositionUpdates();
    check.fail(exception);

    // Assert
    verify(exception, never()).startResolutionForResult(any(), anyInt());
    verifyNoInteractions(mockErrorCallback);
  }

  @Test
  public void stopPositionUpdates_beforeResolutionIsAccepted_doesNotRequestUpdates()
      throws Exception {
    // Arrange
    SettingsCheck check = new SettingsCheck();
    FusedLocationClient client = startClient(check);
    ResolvableApiException exception = mock(ResolvableApiException.class);
    when(exception.getStatusCode()).thenReturn(LocationSettingsStatusCodes.RESOLUTION_REQUIRED);
    check.fail(exception);
    ArgumentCaptor<Integer> requestCode = ArgumentCaptor.forClass(Integer.class);
    verify(exception).startResolutionForResult(eq(mockActivity), requestCode.capture());

    // Act
    client.stopPositionUpdates();
    client.onActivityResult(requestCode.getValue(), Activity.RESULT_OK);

    // Assert
    verifyUpdatesNeverRequested();
  }

  @Test
  public void stopPositionUpdates_afterSettingsCheckSucceeds_removesRequestedUpdates() {
    // Arrange
    SettingsCheck check = new SettingsCheck();
    FusedLocationClient client = startClient(check);
    check.succeed();
    ArgumentCaptor<LocationCallback> callback = ArgumentCaptor.forClass(LocationCallback.class);
    verify(mockProviderClient)
        .requestLocationUpdates(any(LocationRequest.class), callback.capture(), any());

    // Act
    client.stopPositionUpdates();

    // Assert
    verify(mockProviderClient).removeLocationUpdates(callback.getValue());
  }

  @Test
  public void startPositionUpdates_rightAfterCancellingAnotherClient_requestsUpdatesOnce() {
    // Arrange
    SettingsCheck cancelledCheck = new SettingsCheck();
    startClient(cancelledCheck).stopPositionUpdates();
    SettingsCheck activeCheck = new SettingsCheck();
    startClient(activeCheck);

    // Act
    cancelledCheck.succeed();
    activeCheck.succeed();

    // Assert
    verify(mockProviderClient)
        .requestLocationUpdates(any(LocationRequest.class), any(LocationCallback.class), any());
  }

  private FusedLocationClient startClient(SettingsCheck check) {
    when(mockSettingsClient.checkLocationSettings(any(LocationSettingsRequest.class)))
        .thenReturn(check.task);
    FusedLocationClient client =
        new FusedLocationClient(mockContext, LocationOptions.parseArguments(null));
    client.startPositionUpdates(mockActivity, mockPositionChangedCallback, mockErrorCallback);
    check.captureListeners();
    return client;
  }

  private void verifyUpdatesNeverRequested() {
    verify(mockProviderClient, never())
        .requestLocationUpdates(any(LocationRequest.class), any(LocationCallback.class), any());
  }

  @SuppressWarnings("unchecked")
  private static class SettingsCheck {
    final Task<LocationSettingsResponse> task = mock(Task.class);
    final ArgumentCaptor<OnSuccessListener<LocationSettingsResponse>> successListener =
        ArgumentCaptor.forClass(OnSuccessListener.class);
    final ArgumentCaptor<OnFailureListener> failureListener =
        ArgumentCaptor.forClass(OnFailureListener.class);

    SettingsCheck() {
      when(task.addOnSuccessListener(any())).thenReturn(task);
      when(task.addOnFailureListener(any())).thenReturn(task);
    }

    void captureListeners() {
      verify(task).addOnSuccessListener(successListener.capture());
      verify(task).addOnFailureListener(failureListener.capture());
    }

    void succeed() {
      successListener.getValue().onSuccess(mock(LocationSettingsResponse.class));
    }

    void fail(Exception exception) {
      failureListener.getValue().onFailure(exception);
    }
  }
}
