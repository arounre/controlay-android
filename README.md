# Controlay (Android App)

<p align="center">
  <img title="Controlay Logo" src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.webp" alt="Controlay logo" width="150">
</p>

This is the Android companion app for **Controlay**, a wireless bridge that relays input from your Bluetooth game controller directly to your PC over your local network. 

⚠️ **Note:** To use this app, you must also run the [**Controlay PC Receiver**](https://github.com/arounre/controlay) on your Windows machine.

## Controller Compatibility
Controlay is designed to work with standard Android input events, meaning it should work with **almost any Bluetooth controller** that can pair with your Android device. 

**Confirmed to work with:**
- PlayStation 5 DualSense
- Nintendo Joy-Cons (can be paired as a single controller)
- Nintendo Switch Pro Controller

## Building from Source
This is a standard Android project built with Kotlin and Gradle.

1. **Prerequisites:** Ensure you have the latest version of [Android Studio](https://developer.android.com/studio) installed.
2. **Clone the repository:**
   ```bash
   git clone https://github.com/arounre/controlay-android.git
3. **Open the project:** Launch Android Studio, select **Open**, and navigate to the cloned `controlay-android` directory.
4. **Sync and Build:** Allow Gradle to automatically sync the project dependencies. Once finished, you can build the APK via `Build > Build Bundle(s) / APK(s) > Build APK(s)`, or run it directly on a connected device/emulator by clicking the **Run** button.

## License
This project is licensed under the **GNU General Public License v3.0**. See the [LICENSE](./LICENSE) file for more details.