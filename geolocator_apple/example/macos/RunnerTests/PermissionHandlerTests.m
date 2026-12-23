//
//  PermissionHandlerTests.m
//  RunnerTests
//

@import XCTest;
@import geolocator_apple;

@interface PermissionHandler (Test)
- (CLLocationManager *) createStatusManager;
@end

@interface FakeLocationManager : NSObject
@property (weak) id<CLLocationManagerDelegate> delegate;
@property CLAuthorizationStatus status;
@end

@implementation FakeLocationManager
@end

@interface FakePermissionHandler : PermissionHandler
@property (strong) NSNumber *statusToReport;
@property BOOL omitsRunLoopSource;
@property (weak) FakeLocationManager *manager;
@property (strong) NSPort *runLoopSource;
@property NSUInteger createCount;
@property BOOL createdOnMainThread;
@property BOOL readOnMainThread;
@end

@implementation FakePermissionHandler

- (CLLocationManager *) createStatusManager {
  FakeLocationManager *manager = [[FakeLocationManager alloc] init];
  self.manager = manager;
  self.createCount += 1;
  self.createdOnMainThread = NSThread.isMainThread;

  NSRunLoop *runLoop = [NSRunLoop currentRunLoop];
  if (!self.omitsRunLoopSource) {
    self.runLoopSource = [NSPort port];
    [runLoop addPort:self.runLoopSource forMode:NSDefaultRunLoopMode];
  }
  if (self.statusToReport) {
    [self report:self.statusToReport.intValue from:manager on:runLoop];
  }

  return (CLLocationManager *)manager;
}

// Uses a timer: like a real authorization callback, it does not make runMode:beforeDate: return.
- (void) report:(CLAuthorizationStatus)status from:(FakeLocationManager *)manager on:(NSRunLoop *)runLoop {
  dispatch_after(dispatch_time(DISPATCH_TIME_NOW, 50 * NSEC_PER_MSEC), dispatch_get_global_queue(QOS_CLASS_USER_INITIATED, 0), ^{
    CFRunLoopTimerRef timer = CFRunLoopTimerCreateWithHandler(NULL, CFAbsoluteTimeGetCurrent(), 0, 0, 0, ^(CFRunLoopTimerRef firedTimer) {
      manager.status = status;
      [manager.delegate locationManager:(CLLocationManager *)manager didChangeAuthorizationStatus:status];
    });
    CFRunLoopAddTimer([runLoop getCFRunLoop], timer, kCFRunLoopDefaultMode);
    CFRelease(timer);
  });
}

- (CLAuthorizationStatus) checkPermission {
  if (NSThread.isMainThread) {
    self.readOnMainThread = YES;
  }
  if (self.runLoopSource) {
    [[NSRunLoop currentRunLoop] removePort:self.runLoopSource forMode:NSDefaultRunLoopMode];
  }

  FakeLocationManager *manager = self.manager;
  return manager ? manager.status : kCLAuthorizationStatusNotDetermined;
}

@end

@interface PermissionHandlerTests : XCTestCase
@end

@implementation PermissionHandlerTests

- (CLAuthorizationStatus) check:(PermissionHandler *)handler timeout:(NSTimeInterval)timeout {
  XCTestExpectation *expectation = [self expectationWithDescription:@"checkPermissionInBackground completes"];
  __block CLAuthorizationStatus result = kCLAuthorizationStatusNotDetermined;
  [handler checkPermissionInBackground:^(CLAuthorizationStatus status) {
    XCTAssertTrue(NSThread.isMainThread);
    result = status;
    [expectation fulfill];
  }];
  [self waitForExpectations:@[expectation] timeout:timeout];
  return result;
}

- (void)testFirstCheckReturnsTheReportedStatus {
  FakePermissionHandler *handler = [[FakePermissionHandler alloc] init];
  handler.statusToReport = @(kCLAuthorizationStatusAuthorizedAlways);

  XCTAssertEqual([self check:handler timeout:8], kCLAuthorizationStatusAuthorizedAlways);
  XCTAssertEqual([self check:handler timeout:8], kCLAuthorizationStatusAuthorizedAlways);
  XCTAssertEqual(handler.createCount, 1);
}

- (void)testUndeterminedReportEndsTheWait {
  FakePermissionHandler *handler = [[FakePermissionHandler alloc] init];
  handler.statusToReport = @(kCLAuthorizationStatusNotDetermined);

  XCTAssertEqual([self check:handler timeout:2], kCLAuthorizationStatusNotDetermined);
  XCTAssertEqual(handler.createCount, 1);
}

- (void)testManagerAndStatusStayOffTheMainThread {
  FakePermissionHandler *handler = [[FakePermissionHandler alloc] init];
  handler.statusToReport = @(kCLAuthorizationStatusAuthorizedAlways);

  [self check:handler timeout:8];

  XCTAssertEqual(handler.createCount, 1);
  XCTAssertFalse(handler.createdOnMainThread);
  XCTAssertFalse(handler.readOnMainThread);
}

- (void)testConcurrentChecksShareOneManager {
  FakePermissionHandler *handler = [[FakePermissionHandler alloc] init];
  handler.statusToReport = @(kCLAuthorizationStatusAuthorizedAlways);
  XCTestExpectation *expectation = [self expectationWithDescription:@"all checks complete"];
  expectation.expectedFulfillmentCount = 10;

  for (int i = 0; i < 10; i++) {
    [handler checkPermissionInBackground:^(CLAuthorizationStatus status) {
      XCTAssertEqual(status, kCLAuthorizationStatusAuthorizedAlways);
      [expectation fulfill];
    }];
  }

  [self waitForExpectations:@[expectation] timeout:8];
  XCTAssertEqual(handler.createCount, 1);
}

- (void)testCheckCompletesWithoutAReport {
  FakePermissionHandler *handler = [[FakePermissionHandler alloc] init];
  NSDate *start = [NSDate date];

  XCTAssertEqual([self check:handler timeout:8], kCLAuthorizationStatusNotDetermined);
  XCTAssertGreaterThan(-start.timeIntervalSinceNow, 4.5);
  XCTAssertEqual([self check:handler timeout:1], kCLAuthorizationStatusNotDetermined);
  XCTAssertEqual(handler.createCount, 1);
}

- (void)testWaitContinuesWithoutARunLoopSource {
  FakePermissionHandler *handler = [[FakePermissionHandler alloc] init];
  handler.statusToReport = @(kCLAuthorizationStatusAuthorizedAlways);
  handler.omitsRunLoopSource = YES;

  XCTAssertEqual([self check:handler timeout:8], kCLAuthorizationStatusAuthorizedAlways);
}

- (void)testLaterStatusChangeIsReturned {
  FakePermissionHandler *handler = [[FakePermissionHandler alloc] init];
  handler.statusToReport = @(kCLAuthorizationStatusAuthorizedAlways);
  [self check:handler timeout:8];

  handler.manager.status = kCLAuthorizationStatusDenied;

  XCTAssertEqual([self check:handler timeout:8], kCLAuthorizationStatusDenied);
}

@end
