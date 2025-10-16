# WARP.md

This file provides guidance to WARP (warp.dev) when working with code in this repository.

## Project Overview

CameraPreviewApp is an Android application that provides real-time camera streaming capabilities with RTMP broadcasting. The app allows users to capture video from the device camera, configure quality settings, and stream to an RTMP server.

## Core Architecture

### Main Components

1. **MainActivity.kt** - Central activity managing camera preview, streaming, and UI interactions
2. **RtmpCamera2** - Core streaming component from RootEncoder library for RTMP transmission
3. **OpenGlView** - Hardware-accelerated view for camera preview rendering
4. **libstreaming** - Legacy streaming library included as submodule (supports RTSP/RTP protocols)

### Key Dependencies

- **RootEncoder library** (`com.github.pedroSG94.RootEncoder:library:2.6.3`) - Primary streaming engine
- **CameraX** - Modern Android camera API for camera operations
- **OpenGL** - Hardware-accelerated video rendering
- **libstreaming** - Additional streaming protocols support

### Streaming Architecture

The app uses a dual-approach architecture:
- **Primary**: RtmpCamera2 for modern RTMP streaming with hardware encoding
- **Legacy**: libstreaming for RTSP/RTP protocols (available but not actively used in main app)

## Development Commands

### Build and Run
```bash
# Build debug APK
./gradlew assembleDebug

# Build and install on connected device
./gradlew installDebug

# Build release APK
./gradlew assembleRelease

# Clean project
./gradlew clean
```

### Testing
```bash
# Run unit tests
./gradlew test

# Run instrumented tests on connected device
./gradlew connectedAndroidTest

# Run specific test class
./gradlew test --tests com.example.camerapreviewapp.MainActivityTest
```

### Development Tools
```bash
# Check for dependency updates
./gradlew dependencyUpdates

# Generate dependency report
./gradlew dependencies

# Lint check
./gradlew lint
```

## Configuration Details

### Target Configuration
- **Minimum SDK**: 24 (Android 7.0)
- **Target SDK**: 35
- **Compile SDK**: 35
- **Kotlin**: 2.2.0
- **Java**: 17

### Key Permissions
- `CAMERA` - Camera access for video capture
- `RECORD_AUDIO` - Audio recording for stream
- `INTERNET` - Network access for RTMP streaming
- `ACCESS_NETWORK_STATE` - Network state monitoring

### RTMP Configuration
Default RTMP URL is configured in MainActivity.kt:
```kotlin
private val rtmpUrl = "rtmp://192.168.77.226/live/stream"
```

### Video Quality Profiles
Three predefined quality settings:
- **480p**: 640x480, 1.2 Mbps
- **720p**: 1280x720, 2.5 Mbps (default)
- **1080p**: 1920x1080, 3.5 Mbps

## Development Guidelines

### Camera Integration
- App uses both modern CameraX and legacy Camera APIs through RootEncoder
- Surface readiness must be verified before starting preview
- Permission handling follows Android runtime permission model

### Streaming Implementation
- RTMP streaming requires network connectivity verification
- Quality changes require stopping and restarting the stream
- ConnectChecker interface provides streaming status callbacks

### UI Considerations
- OpenGlView requires valid Surface before camera operations
- Quality switching temporarily disables UI controls
- Russian language strings are used in UI elements

### Error Handling
- Stream connection failures automatically trigger cleanup
- Camera permission denials show user-friendly messages
- Codec preparation failures prevent streaming attempts

## Testing Strategy

### Manual Testing
- Test camera preview startup on various devices
- Verify RTMP streaming to external servers
- Test quality switching during active streams
- Validate permission request flows

### Automated Testing
- Unit tests should focus on quality configuration logic
- UI tests should verify button interactions and permission flows
- Integration tests should mock RTMP connections

## Libstreaming Submodule

The project includes libstreaming as a git submodule for additional streaming protocol support:

### Initialization
```bash
git submodule init
git submodule update
```

### Supported Features
- RTSP server/client functionality
- RTP/UDP streaming protocols
- H.264, H.263, AAC, AMR codec support
- SDP session description generation

### Usage Notes
- libstreaming provides alternative to RtmpCamera2 for specific use cases
- Supports older Android versions (4.0+)
- Includes comprehensive examples in libstreaming-examples/
