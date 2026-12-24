package com.baseflow.geolocator.permission;

import static android.Manifest.permission.ACCESS_BACKGROUND_LOCATION;
import static android.Manifest.permission.ACCESS_COARSE_LOCATION;
import static android.Manifest.permission.ACCESS_FINE_LOCATION;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mockStatic;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.MockitoAnnotations;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class PermissionManagerTest {
  private static final int ANDROID_9 = 28;
  private static final int ANDROID_16 = 36;

  @Mock Activity mockActivity;
  AutoCloseable mockCloseable;
  MockedStatic<PermissionUtils> mockPermissionUtils;
  MockedStatic<ContextCompat> mockContextCompat;
  MockedStatic<ActivityCompat> mockActivityCompat;

  private final PermissionManager permissionManager = PermissionManager.getInstance();
  private final Set<String> declared =
      new HashSet<>(
          Arrays.asList(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION, ACCESS_BACKGROUND_LOCATION));
  private final Set<String> granted = new HashSet<>();
  private final List<String> requested = new ArrayList<>();
  private boolean shouldShowRationale = false;
  private int originalSdkInt;

  @Before
  public void setUp() throws Exception {
    mockCloseable = MockitoAnnotations.openMocks(this);
    mockPermissionUtils = mockStatic(PermissionUtils.class);
    mockContextCompat = mockStatic(ContextCompat.class);
    mockActivityCompat = mockStatic(ActivityCompat.class);

    mockPermissionUtils
        .when(() -> PermissionUtils.hasPermissionInManifest(any(), anyString()))
        .thenAnswer(invocation -> declared.contains(invocation.<String>getArgument(1)));
    mockContextCompat
        .when(() -> ContextCompat.checkSelfPermission(any(), anyString()))
        .thenAnswer(invocation -> grantResult(invocation.getArgument(1)));
    mockActivityCompat
        .when(() -> ActivityCompat.shouldShowRequestPermissionRationale(any(), anyString()))
        .thenAnswer(invocation -> shouldShowRationale);
    mockActivityCompat
        .when(() -> ActivityCompat.requestPermissions(any(), any(), anyInt()))
        .thenAnswer(
            invocation -> {
              requested.addAll(Arrays.asList(invocation.<String[]>getArgument(1)));
              return null;
            });

    originalSdkInt = Build.VERSION.SDK_INT;
    setSdkInt(ANDROID_16);
  }

  @After
  public void tearDown() throws Exception {
    setSdkInt(originalSdkInt);
    mockActivityCompat.close();
    mockContextCompat.close();
    mockPermissionUtils.close();
    mockCloseable.close();
  }

  @Test
  public void requestPermission_whenAlreadyAlways_returnsAlways() throws Exception {
    granted.addAll(declared);

    assertEquals(LocationPermission.always, requestPermissionAndGrant());
    assertArrayEquals(
        new String[] {ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION},
        requested.toArray(new String[0]));
  }

  @Test
  public void requestPermission_whenAlreadyAlwaysWithApproximateLocation_returnsAlways()
      throws Exception {
    granted.addAll(Arrays.asList(ACCESS_COARSE_LOCATION, ACCESS_BACKGROUND_LOCATION));

    assertEquals(LocationPermission.always, requestPermissionAndGrant());
  }

  @Test
  public void requestPermission_whenForegroundIsGranted_returnsWhileInUse() throws Exception {
    assertEquals(
        LocationPermission.whileInUse,
        requestPermissionAndGrant(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION));
  }

  @Test
  public void requestPermission_whenWhileInUseAndBackgroundIsDenied_returnsWhileInUse()
      throws Exception {
    granted.addAll(Arrays.asList(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION));

    assertEquals(LocationPermission.whileInUse, requestPermissionAndGrant());
  }

  @Test
  public void requestPermission_whenWhileInUseAndBackgroundIsGranted_returnsAlways()
      throws Exception {
    granted.addAll(Arrays.asList(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION));

    assertEquals(LocationPermission.always, requestPermissionAndGrant(ACCESS_BACKGROUND_LOCATION));
  }

  @Test
  public void requestPermission_whenDenied_returnsDenied() throws Exception {
    shouldShowRationale = true;

    assertEquals(LocationPermission.denied, requestPermissionAndGrant());
  }

  @Test
  public void requestPermission_whenDeniedForever_returnsDeniedForever() throws Exception {
    assertEquals(LocationPermission.deniedForever, requestPermissionAndGrant());
  }

  @Test
  public void requestPermission_whenBackgroundIsNotInManifest_returnsWhileInUse()
      throws Exception {
    declared.remove(ACCESS_BACKGROUND_LOCATION);
    granted.addAll(declared);

    assertEquals(LocationPermission.whileInUse, requestPermissionAndGrant());
  }

  @Test
  public void requestPermission_whenGrantedBeforeAndroid10_returnsAlways() throws Exception {
    setSdkInt(ANDROID_9);

    assertEquals(
        LocationPermission.always,
        requestPermissionAndGrant(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION));
  }

  private LocationPermission requestPermissionAndGrant(String... newlyGranted) throws Exception {
    List<LocationPermission> results = new ArrayList<>();
    permissionManager.requestPermission(
        mockActivity,
        results::add,
        error -> {
          throw new AssertionError(error);
        });

    granted.addAll(Arrays.asList(newlyGranted));
    permissionManager.onRequestPermissionsResult(
        109,
        requested.toArray(new String[0]),
        requested.stream().mapToInt(this::grantResult).toArray());

    assertEquals(1, results.size());
    return results.get(0);
  }

  private int grantResult(String permission) {
    return granted.contains(permission)
        ? PackageManager.PERMISSION_GRANTED
        : PackageManager.PERMISSION_DENIED;
  }

  // Build.VERSION.SDK_INT is 0 in local unit tests and, being static final, cannot be set through
  // plain reflection.
  private static void setSdkInt(int sdkInt) throws Exception {
    Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
    Field unsafeField = unsafeClass.getDeclaredField("theUnsafe");
    unsafeField.setAccessible(true);
    Object unsafe = unsafeField.get(null);
    Field field = Build.VERSION.class.getField("SDK_INT");
    Object base = unsafeClass.getMethod("staticFieldBase", Field.class).invoke(unsafe, field);
    Object offset = unsafeClass.getMethod("staticFieldOffset", Field.class).invoke(unsafe, field);
    unsafeClass
        .getMethod("putInt", Object.class, long.class, int.class)
        .invoke(unsafe, base, offset, sdkInt);
  }
}
