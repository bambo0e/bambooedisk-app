// Check only the geometry of a normal visible window owned by the tested app.
// No window titles, screenshots or other applications' metadata are logged.
#import <Foundation/Foundation.h>
#import <CoreGraphics/CoreGraphics.h>
#include <stdio.h>

int main(int argc, const char *argv[]) {
    @autoreleasepool {
        if (argc < 2) return 2;
        NSArray *windows = CFBridgingRelease(CGWindowListCopyWindowInfo(
            kCGWindowListOptionOnScreenOnly | kCGWindowListExcludeDesktopElements,
            kCGNullWindowID));
        for (NSDictionary *window in windows) {
            pid_t owner = [window[(__bridge NSString *)kCGWindowOwnerPID] intValue];
            BOOL match = NO;
            for (int i = 1; i < argc; ++i) {
                if (owner > 0 && owner == atoi(argv[i])) match = YES;
            }
            if (!match || [window[(__bridge NSString *)kCGWindowLayer] intValue] != 0 ||
                [window[(__bridge NSString *)kCGWindowAlpha] doubleValue] <= 0.0) continue;
            CGRect frame = CGRectZero;
            if (!CGRectMakeWithDictionaryRepresentation(
                    (__bridge CFDictionaryRef)window[(__bridge NSString *)kCGWindowBounds],
                    &frame)) continue;
            if (frame.size.width >= 400 && frame.size.height >= 300) {
                printf("bambooedisk window visible: %.0f x %.0f\n", frame.size.width, frame.size.height);
                return 0;
            }
        }
        return 1;
    }
}
