package com.baseflow.geolocator.location;

import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.location.LocationManager;

import com.google.android.gms.location.LocationServices;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.MockitoAnnotations;

public class FusedLocationClientServiceStatusTest {
  @Mock Context mockContext;
  @Mock LocationManager mockLocationManager;
  @Mock LocationServiceListener mockListener;
  AutoCloseable mockCloseable;
  MockedStatic<LocationServices> mockLocationServices;

  @Before
  public void setUp() {
    mockCloseable = MockitoAnnotations.openMocks(this);
    mockLocationServices = mockStatic(LocationServices.class);
    when(mockContext.getSystemService(Context.LOCATION_SERVICE)).thenReturn(mockLocationManager);
  }

  @After
  public void tearDown() throws Exception {
    mockLocationServices.close();
    mockCloseable.close();
  }

  @Test
  public void isLocationServiceEnabled_whenSystemProvidersAreDisabled_returnsFalse() {
    new FusedLocationClient(mockContext, null).isLocationServiceEnabled(mockListener);

    verify(mockListener).onLocationServiceResult(false);
  }

  @Test
  public void isLocationServiceEnabled_whenOnlyGpsIsEnabled_returnsTrue() {
    when(mockLocationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)).thenReturn(true);

    new FusedLocationClient(mockContext, null).isLocationServiceEnabled(mockListener);

    verify(mockListener).onLocationServiceResult(true);
  }

  @Test
  public void isLocationServiceEnabled_whenOnlyNetworkIsEnabled_returnsTrue() {
    when(mockLocationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)).thenReturn(true);

    new FusedLocationClient(mockContext, null).isLocationServiceEnabled(mockListener);

    verify(mockListener).onLocationServiceResult(true);
  }
}
