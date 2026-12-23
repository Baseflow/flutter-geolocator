@import geolocator_apple.Private;
@import XCTest;

#import <CoreLocation/CoreLocation.h>

@interface LocationDistanceMapperTests : XCTestCase
@end

@implementation LocationDistanceMapperTests

- (void)testNilMapsToNoFilter {
  XCTAssertEqual([LocationDistanceMapper toCLLocationDistance:nil], kCLDistanceFilterNone);
}

- (void)testZeroMapsToNoFilter {
  XCTAssertEqual([LocationDistanceMapper toCLLocationDistance:@0], kCLDistanceFilterNone);
}

- (void)testNegativeValuesMapToNoFilter {
  XCTAssertEqual([LocationDistanceMapper toCLLocationDistance:@-1], kCLDistanceFilterNone);
  XCTAssertEqual([LocationDistanceMapper toCLLocationDistance:@-5], kCLDistanceFilterNone);
}

- (void)testPositiveValueIsKept {
  XCTAssertEqual([LocationDistanceMapper toCLLocationDistance:@1], 1);
  XCTAssertEqual([LocationDistanceMapper toCLLocationDistance:@100], 100);
}

@end
