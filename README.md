# RPR - Radio Player Recorder

A feature-rich internet radio player for Android with recording capabilities.

## Features

- 🎵 **Internet Radio Streaming** - Listen to online radio stations
- 🔴 **Recording** - Record radio broadcasts to your device
- 🔊 **Volume Control** - Adjustable volume slider
- ⭐ **Station Management** - Add, remove, and organize your favorite stations
- 💾 **Persistent Storage** - Your stations are saved between app sessions
- 🎨 **Modern UI** - Clean Material Design interface
- 🔄 **Background Playback** - Continue listening while using other apps

## Screenshots

[Add screenshots here when available]

## Installation

### From F-Droid (Recommended)
1. Install [F-Droid](https://f-droid.org/)
2. Search for "RPR"
3. Install the app

### Manual Installation
1. Download the latest APK from [Releases](https://github.com/goro-Serg/RPR/releases)
2. Enable "Install from unknown sources" in your Android settings
3. Install the APK

## Usage

1. **Add Radio Stations**: Enter station name and URL in the "Add Station" section
2. **Play Music**: Tap the play button (▶) on any station
3. **Record**: Tap the record button (🔴) to start recording
4. **Volume Control**: Use the slider at the top to adjust volume
5. **Manage Stations**: Delete unwanted stations with the trash icon (🗑)

## Default Stations

The app comes with these pre-loaded stations:
- Серебряный дождь
- Lounge96  
- KisKis

## Permissions

- **Internet**: Required for streaming radio
- **Storage**: Required for recording audio
- **Foreground Service**: Required for background playback
- **Notifications**: Required for playback controls

## Building from Source

```bash
git clone https://github.com/goro-Serg/RPR.git
cd RPR
./gradlew assembleDebug
```

## Contributing

Contributions are welcome! Please feel free to submit a Pull Request.

## License

This project is licensed under the GPL-3.0 License - see the [LICENSE](LICENSE) file for details.

## Support

If you encounter any issues or have questions, please:
1. Check the [Issues](https://github.com/goro-Serg/RPR/issues) page
2. Create a new issue if your problem isn't already reported

## Changelog

### Version 1.1
- Fixed station persistence issues
- Improved UI colors and visibility
- Added volume control slider at top
- Enhanced error handling and logging

### Version 1.0
- Initial release
- Basic radio streaming functionality
- Recording capability
- Station management
