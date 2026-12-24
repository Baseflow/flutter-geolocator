package com.baseflow.geolocator.location;

import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;

import androidx.core.app.NotificationCompat;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockedConstruction;
import org.mockito.MockitoAnnotations;

import java.util.HashMap;
import java.util.Map;

public class BackgroundNotificationTest {
  private static final String PACKAGE_NAME = "com.example.app";
  private static final int CONFIGURED_ICON = 1;
  private static final int APPLICATION_ICON = 2;

  @Mock Context mockContext;
  @Mock Resources mockResources;
  @Mock PackageManager mockPackageManager;
  final ApplicationInfo applicationInfo = mock(ApplicationInfo.class);
  AutoCloseable mockCloseable;
  MockedConstruction<NotificationCompat.Builder> mockBuilders;

  @Before
  public void setUp() {
    mockCloseable = MockitoAnnotations.openMocks(this);
    mockBuilders =
        mockConstruction(
            NotificationCompat.Builder.class, withSettings().defaultAnswer(RETURNS_SELF));

    when(mockContext.getResources()).thenReturn(mockResources);
    when(mockContext.getPackageManager()).thenReturn(mockPackageManager);
    when(mockContext.getPackageName()).thenReturn(PACKAGE_NAME);
    when(mockContext.getApplicationInfo()).thenReturn(applicationInfo);
  }

  @After
  public void tearDown() throws Exception {
    mockBuilders.close();
    mockCloseable.close();
  }

  @Test
  public void usesConfiguredIconWhenItExists() {
    when(mockResources.getIdentifier("custom_icon", "drawable", PACKAGE_NAME))
        .thenReturn(CONFIGURED_ICON);
    applicationInfo.icon = APPLICATION_ICON;

    createNotification();

    verifySmallIcon(CONFIGURED_ICON);
  }

  @Test
  public void usesApplicationIconWhenConfiguredIconDoesNotExist() {
    applicationInfo.icon = APPLICATION_ICON;

    createNotification();

    verifySmallIcon(APPLICATION_ICON);
  }

  @Test
  public void usesSystemIconWhenApplicationHasNoIcon() {
    createNotification();

    verifySmallIcon(android.R.drawable.sym_def_app_icon);
  }

  private void createNotification() {
    Map<String, Object> icon = new HashMap<>();
    icon.put("name", "custom_icon");
    icon.put("defType", "drawable");
    Map<String, Object> arguments = new HashMap<>();
    arguments.put("notificationTitle", "title");
    arguments.put("notificationText", "text");
    arguments.put("notificationChannelName", "channel");
    arguments.put("notificationIcon", icon);
    arguments.put("enableWifiLock", false);
    arguments.put("enableWakeLock", false);
    arguments.put("setOngoing", false);

    new BackgroundNotification(
        mockContext, "channel_id", 1, ForegroundNotificationOptions.parseArguments(arguments));
  }

  private void verifySmallIcon(int expected) {
    NotificationCompat.Builder builder = mockBuilders.constructed().get(0);
    verify(builder).setSmallIcon(expected);
    verify(builder).setContentTitle("title");
    verify(builder).setContentText("text");
  }
}
