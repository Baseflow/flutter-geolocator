//
//  PermissionHandler.m
//  geolocator
//
//  Created by Maurits van Beusekom on 26/06/2020.
//

#import "../include/geolocator_apple/Handlers/PermissionHandler.h"
#import "../include/geolocator_apple/Constants/ErrorCodes.h"

@interface PermissionHandler() <CLLocationManagerDelegate>

@property (strong, nonatomic) CLLocationManager *locationManager;
@property (strong, nonatomic) PermissionConfirmation confirmationHandler;
@property (strong, nonatomic) PermissionError errorHandler;

@end

#if TARGET_OS_OSX
static double const kFirstAuthorizationReportTimeoutInSeconds = 5.0;

@interface AuthorizationReport : NSObject <CLLocationManagerDelegate>
@property (nonatomic) BOOL received;
@end

@implementation AuthorizationReport

- (void) locationManager:(CLLocationManager *)manager didChangeAuthorizationStatus:(CLAuthorizationStatus)status {
  self.received = YES;
  CFRunLoopStop(CFRunLoopGetCurrent());
}

@end

@interface PermissionHandler()

@property (strong, nonatomic) CLLocationManager *statusManager;

@end
#endif

@implementation PermissionHandler

- (CLLocationManager *) getLocationManager {
  if (!self.locationManager) {
    self.locationManager = [[CLLocationManager alloc] init];
  }
  
  return self.locationManager;
}

- (CLAuthorizationStatus) checkPermission {
  return [CLLocationManager authorizationStatus];
}

- (void) checkPermissionInBackground:(PermissionConfirmation)completionHandler {
  dispatch_async(dispatch_get_global_queue(QOS_CLASS_USER_INITIATED, 0), ^{
#if TARGET_OS_OSX
    [self keepStatusManager];
#endif
    CLAuthorizationStatus status = [self checkPermission];
    dispatch_async(dispatch_get_main_queue(), ^{
      completionHandler(status);
    });
  });
}

#if TARGET_OS_OSX
- (CLLocationManager *) createStatusManager {
  return [[CLLocationManager alloc] init];
}

// macOS reports "not determined" until a location manager has reported once, and again after the last one is released.
- (void) keepStatusManager {
  @synchronized (self) {
    if (self.statusManager) {
      return;
    }

    AuthorizationReport *report = [[AuthorizationReport alloc] init];
    self.statusManager = [self createStatusManager];
    self.statusManager.delegate = report;

    NSDate *deadline = [NSDate dateWithTimeIntervalSinceNow:kFirstAuthorizationReportTimeoutInSeconds];
    while (!report.received && deadline.timeIntervalSinceNow > 0) {
      if (![[NSRunLoop currentRunLoop] runMode:NSDefaultRunLoopMode beforeDate:deadline]) {
        [NSThread sleepForTimeInterval:0.005];
      }
    }
  }
}
#endif

- (void) requestPermission:(PermissionConfirmation)confirmationHandler
              errorHandler:(PermissionError)errorHandler {
  [self checkPermissionInBackground:^(CLAuthorizationStatus authorizationStatus) {
    [self requestPermission:confirmationHandler
               errorHandler:errorHandler
        authorizationStatus:authorizationStatus];
  }];
}

- (void) requestPermission:(PermissionConfirmation)confirmationHandler
              errorHandler:(PermissionError)errorHandler
       authorizationStatus:(CLAuthorizationStatus)authorizationStatus {
  // When we already have permission we don't have to request it again
  if (authorizationStatus != kCLAuthorizationStatusNotDetermined) {
    confirmationHandler(authorizationStatus);
    return;
  }
  
  if (self.confirmationHandler) {
    // Permission request is already running, return immediatly with error
    errorHandler(GeolocatorErrorPermissionRequestInProgress,
                 @"A request for location permissions is already running, please wait for it to complete before doing another request.");
    return;
  }
  
  self.confirmationHandler = confirmationHandler;
  self.errorHandler = errorHandler;
  CLLocationManager *locationManager = [self getLocationManager];
  locationManager.delegate = self;
  
#if TARGET_OS_OSX
  if ([[NSBundle mainBundle] objectForInfoDictionaryKey:@"NSLocationUsageDescription"] != nil) {
    if (@available(macOS 10.15, *)) {
      [locationManager requestAlwaysAuthorization];
    }
  }
#else
  if ([[NSBundle mainBundle] objectForInfoDictionaryKey:@"NSLocationWhenInUseUsageDescription"] != nil) {
    [locationManager requestWhenInUseAuthorization];
  }
#if !BYPASS_PERMISSION_LOCATION_ALWAYS
  else if ([self containsLocationAlwaysDescription]) {
    [locationManager requestAlwaysAuthorization];
  }
#endif
#endif
  else {
    if (self.errorHandler) {
      self.errorHandler(GeolocatorErrorPermissionDefinitionsNotFound,
                        @"Permission definitions not found in the app's Info.plist. Please make sure to "
                        "add either NSLocationWhenInUseUsageDescription or "
                        "NSLocationAlwaysUsageDescription to the app's Info.plist file on iOS. If running on macOS please add NSLocationUsageDescription to the app's Info.plist file.");
    }
    
    [self cleanUp];
    return;
  }
}

#if !BYPASS_PERMISSION_LOCATION_ALWAYS
- (BOOL) containsLocationAlwaysDescription {
  BOOL containsAlwaysDescription = NO;
  if (@available(iOS 11.0, *)) {
    containsAlwaysDescription = [[NSBundle mainBundle] objectForInfoDictionaryKey:@"NSLocationAlwaysAndWhenInUseUsageDescription"] != nil;
  }
  
  return containsAlwaysDescription
  ? containsAlwaysDescription
  : [[NSBundle mainBundle] objectForInfoDictionaryKey:@"NSLocationAlwaysUsageDescription"] != nil;
}
#endif

- (void) locationManager:(CLLocationManager *)manager didChangeAuthorizationStatus:(CLAuthorizationStatus)status {
  if (status == kCLAuthorizationStatusNotDetermined) {
    return;
  }
  
  if (self.confirmationHandler) {
    self.confirmationHandler(status);
  }
  
  [self cleanUp];
}

- (void) cleanUp {
  self.locationManager = nil;
  self.errorHandler = nil;
  self.confirmationHandler = nil;
}
@end
