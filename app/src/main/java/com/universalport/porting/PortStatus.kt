package com.universalport.porting

enum class PortStatus(val label: String) {
    IMPORTED("Imported"),
    ANALYZING("Analyzing"),
    COMPATIBLE("Compatible"),
    PARTIALLY_COMPATIBLE("Partially compatible"),
    REQUIRES_SOURCE("Requires source code"),
    REQUIRES_MANUAL_WORK("Requires manual work"),
    BUILDING("Building"),
    BUILD_FAILED("Build failed"),
    /** Only set after the game was launched and tested on a device. Never set by analysis. */
    SUCCESSFULLY_PORTED("Successfully ported"),
    UNSUPPORTED("Unsupported")
}
