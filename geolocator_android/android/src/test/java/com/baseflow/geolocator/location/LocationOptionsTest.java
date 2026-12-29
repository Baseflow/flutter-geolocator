package com.baseflow.geolocator.location;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

public class LocationOptionsTest {
  @Test
  public void parseArguments_setsMaxUpdateAgeMillis() {
    // Arrange
    Map<String, Object> arguments = new HashMap<>();
    arguments.put("maxUpdateAge", 30000);

    // Act
    LocationOptions options = LocationOptions.parseArguments(arguments);

    // Assert
    assertEquals(Long.valueOf(30000), options.getMaxUpdateAgeMillis());
  }

  @Test
  public void parseArguments_defaultsMaxUpdateAgeMillisToNull() {
    // Act
    LocationOptions options = LocationOptions.parseArguments(new HashMap<>());

    // Assert
    assertNull(options.getMaxUpdateAgeMillis());
  }

  @Test
  public void parseArguments_mapsReducedAccuracyToLowest() {
    // Arrange
    Map<String, Object> arguments = new HashMap<>();
    arguments.put("accuracy", 6);

    // Act
    LocationOptions options = LocationOptions.parseArguments(arguments);

    // Assert
    assertEquals(LocationAccuracy.lowest, options.getAccuracy());
  }

  @Test
  public void parseArguments_mapsAllAccuracyIndices() {
    LocationAccuracy[] expected = {
      LocationAccuracy.lowest,
      LocationAccuracy.low,
      LocationAccuracy.medium,
      LocationAccuracy.high,
      LocationAccuracy.best,
      LocationAccuracy.bestForNavigation,
      LocationAccuracy.lowest,
    };

    for (int i = 0; i < expected.length; i++) {
      Map<String, Object> arguments = new HashMap<>();
      arguments.put("accuracy", i);

      LocationOptions options = LocationOptions.parseArguments(arguments);

      assertEquals("accuracy index " + i, expected[i], options.getAccuracy());
    }
  }

  @Test
  public void parseArguments_defaultsAccuracyToBest() {
    assertEquals(LocationAccuracy.best, LocationOptions.parseArguments(null).getAccuracy());
    assertEquals(
        LocationAccuracy.best, LocationOptions.parseArguments(new HashMap<>()).getAccuracy());
  }
}
